package io.github.ybshayu.ns.binder;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import io.github.ybshayu.ns.HsaeService;

/**
 * 收音机 / FM 卡片数据+控制客户端。
 *
 * <p><b>为什么是 {@code IRadioManager} 而不是 {@code IRadio}</b>：蓝牙那边用的是
 * {@code IBTMusicManager}（Manager 层），FM 对应也用 Manager 层，两者行为层级一致。
 * 底层 {@code IRadio} 只用来补注册一条更细粒度的频率回调。
 *
 * <p><b>wire 协议（全部来自 autosdk.jar 反编译 + 实车探针验证，不是试出来的）</b>：
 * <pre>
 * 服务   com.hsae.auto.IBINDER_RADIO_MANAGER / com.hsae.auto.IBINDER_RADIO
 * 接口   com.hsae.autosdk.radio.IRadioManager
 *   transact(3)  prev()  -> boolean    上一个台
 *   transact(4)  next()  -> boolean    下一个台
 *   transact(5)  play()                播放（void）
 *   transact(6)  pause()               暂停（void）
 *   transact(14) registerRadioStateListener(cb)     one-way
 *   transact(15) unregisterRadioStateListener(cb)   one-way
 *   transact(16) getRadioInfo() -> RadioInfo（带 null 标记）
 * 接口   com.hsae.autosdk.radio.IRadio
 *   transact(11) registerRadioCallback(cb)          one-way
 *   transact(12) unregisterRadioCallback(cb)        one-way
 *   transact(13) play()  -> boolean
 *   transact(14) pause() -> boolean
 *
 * 回调   com.hsae.autosdk.radio.IRadioStateListener
 *   code 1 onFrequencyChanged(RadioInfo)
 *   code 2 onPresettingFrequencyChanged(RadioInfo, boolean)
 * 回调   com.hsae.autosdk.radio.IRadioCallback
 *   code 1 frequencyChanged(int band, double freq, bool b1, bool b2)  b1 = 立体声
 *   code 2 scanEnd / code 3 astEnd / code 4 autoSearchEnd
 * </pre>
 *
 * <p><b>RadioInfo 的 Parcel 字段顺序必须逐字对齐</b>（反编译原文）：
 * {@code index(long) -> name(String) -> band(int) -> freq(double) -> stereo(int==1) -> effective(int==1)}。
 * 错一位后面全乱。
 *
 * <p><b>立体声会抖</b>：实测同一台上 103.2，b1 在 true/false 之间一分钟跳 4 次。
 * 所以这里做滞回：变亮立即生效，变灭要连续 3 秒才认。
 */
public final class RadioClient {

    private static final String TAG = "RadioClient";

    private static final String MGR_DESC = "com.hsae.autosdk.radio.IRadioManager";
    private static final String RADIO_DESC = "com.hsae.autosdk.radio.IRadio";
    private static final String ST_DESC = "com.hsae.autosdk.radio.IRadioStateListener";
    private static final String CB_DESC = "com.hsae.autosdk.radio.IRadioCallback";

    private static final int MGR_PREV = 3;
    private static final int MGR_NEXT = 4;
    private static final int MGR_PLAY = 5;
    private static final int MGR_PAUSE = 6;
    private static final int MGR_REG_STATE = 14;
    private static final int MGR_UNREG_STATE = 15;
    private static final int MGR_GET_INFO = 16;

    private static final int RADIO_PLAY = 13;
    private static final int RADIO_PAUSE = 14;
    private static final int RADIO_REG_CB = 11;
    private static final int RADIO_UNREG_CB = 12;

    /** 立体声从 true 变 false 后，要连续这么多毫秒才算真的没了。 */
    private static final long STEREO_OFF_HOLD_MS = 3000;

    public interface Listener {
        /** 收音机状态有变化（频率 / 波段 / 立体声 / 预设位）。 */
        void onRadioState(RadioInfo info);
    }

    private final IBinder mgr;
    private final IBinder radio;
    private final Listener listener;
    private final StateStub stateStub = new StateStub();
    private final CbStub cbStub = new CbStub();

    private boolean stateRegistered, cbRegistered;

    /* 当前稳定状态。stereo 走滞回，其余直接更新。 */
    private int band = -1;
    private double freq = -1;
    private boolean stereoStable;
    private long stereoOffSince;
    private long presetIndex = -1;
    private String name = "";

    private RadioClient(IBinder mgr, IBinder radio, Listener l) {
        this.mgr = mgr;
        this.radio = radio;
        this.listener = l;
    }

    /** 两个 binder 至少有一个才返回非 null。 */
    public static RadioClient connect(Listener l) {
        IBinder m = HsaeService.get(HsaeService.RADIO_MANAGER);
        IBinder r = HsaeService.get(HsaeService.RADIO);
        if (m == null && r == null) return null;
        return new RadioClient(m, r, l);
    }

    public boolean hasManager() {
        return mgr != null;
    }

    /* ---------------- 注册 / 注销 ---------------- */

    public boolean register() {
        boolean a = false, b = false;
        if (mgr != null && !stateRegistered) {
            a = oneWay(mgr, MGR_DESC, MGR_REG_STATE, stateStub);
            stateRegistered = a;
        }
        if (radio != null && !cbRegistered) {
            b = oneWay(radio, RADIO_DESC, RADIO_REG_CB, cbStub);
            cbRegistered = b;
        }
        Log.i(TAG, "register state=" + a + " cb=" + b);
        // 注册后立刻拉一次快照，否则要等到第一次频率变化才有数据
        refresh();
        return a || b;
    }

    public void unregister() {
        if (mgr != null && stateRegistered) {
            oneWay(mgr, MGR_DESC, MGR_UNREG_STATE, stateStub);
            stateRegistered = false;
        }
        if (radio != null && cbRegistered) {
            oneWay(radio, RADIO_DESC, RADIO_UNREG_CB, cbStub);
            cbRegistered = false;
        }
    }

    /* ---------------- 控制（和蓝牙同构：一次 transact） ---------------- */

    /** 上一个台。走 IRadioManager.prev()。 */
    public boolean prev() {
        return boolCall(mgr, MGR_DESC, MGR_PREV);
    }

    /** 下一个台。走 IRadioManager.next()。 */
    public boolean next() {
        return boolCall(mgr, MGR_DESC, MGR_NEXT);
    }

    public void play() {
        // Manager 的 play 是 void；底层 IRadio.play 有 boolean 返回值。
        // 先试 Manager（更高层，可能带音频通路），不行再退底层。
        if (!voidCall(mgr, MGR_DESC, MGR_PLAY)) {
            boolCall(radio, RADIO_DESC, RADIO_PLAY);
        }
    }

    public void pause() {
        if (!voidCall(mgr, MGR_DESC, MGR_PAUSE)) {
            boolCall(radio, RADIO_DESC, RADIO_PAUSE);
        }
    }

    /* ---------------- 查询 ---------------- */

    /** 拉一次完整快照。失败返回 null。 */
    public RadioInfo refresh() {
        if (mgr == null) return null;
        Parcel d = begin(MGR_DESC);
        Parcel r = Parcel.obtain();
        try {
            mgr.transact(MGR_GET_INFO, d, r, 0);
            r.readException();
            RadioInfo info = readRadioInfo(r);
            if (info != null) commit(info.band, info.freq, info.stereo, info.index, info.name);
            return info;
        } catch (Throwable t) {
            Log.w(TAG, "getRadioInfo failed: " + t);
            return null;
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    public int band() {
        return band;
    }

    public double freq() {
        return freq;
    }

    public boolean stereo() {
        return stereoStable;
    }

    public String stationName() {
        return name;
    }

    /** 有没有拿到过频率（没拿到时卡片显示"未在播放"）。 */
    public boolean hasData() {
        return freq > 0 || band > 0;
    }

    public void dump() {
        Log.i(TAG, "mgr=" + (mgr != null) + " radio=" + (radio != null)
                + " band=" + bandName(band) + " freq=" + freq
                + " stereo=" + stereoStable + " idx=" + presetIndex);
    }

    /* ---------------- 内部：状态提交与立体声滞回 ---------------- */

    /**
     * 统一入口。所有来的数据（快照 / 两条回调）都走这里，避免各处逻辑不一致。
     */
    private void commit(int newBand, double newFreq, boolean rawStereo, long newIndex, String newName) {
        boolean changed = false;
        if (newBand > 0 && newBand != band) {
            band = newBand;
            changed = true;
        }
        if (newFreq > 0 && Math.abs(newFreq - freq) > 0.001) {
            freq = newFreq;
            changed = true;
            // 换了频率，立体声重新判（不同台之间没有可比性）
            stereoStable = rawStereo;
            stereoOffSince = 0;
        }
        if (newIndex >= 0 && newIndex != presetIndex) {
            presetIndex = newIndex;
            changed = true;
        }
        if (newName != null && !newName.equals(name)) {
            name = newName;
            changed = true;
        }

        /* 立体声滞回：变亮立即生效；变灭要连续 3 秒才认，压住实测的 b1 抖动。 */
        long now = SystemClock.elapsedRealtime();
        if (rawStereo) {
            stereoOffSince = 0;
            if (!stereoStable) {
                stereoStable = true;
                changed = true;
            }
        } else if (stereoStable) {
            if (stereoOffSince == 0) {
                stereoOffSince = now;
            } else if (now - stereoOffSince >= STEREO_OFF_HOLD_MS) {
                stereoStable = false;
                stereoOffSince = 0;
                changed = true;
            }
        }

        if (changed && listener != null) {
            RadioInfo info = new RadioInfo();
            info.band = band;
            info.freq = freq;
            info.stereo = stereoStable;
            info.index = presetIndex;
            info.name = name;
            try {
                listener.onRadioState(info);
            } catch (Throwable ignored) {
            }
        }
    }

    /* ---------------- Parcel 底层 ---------------- */

    private static Parcel begin(String desc) {
        Parcel p = Parcel.obtain();
        p.writeInterfaceToken(desc);
        return p;
    }

    private static boolean boolCall(IBinder b, String desc, int code) {
        if (b == null) return false;
        Parcel d = begin(desc);
        Parcel r = Parcel.obtain();
        try {
            b.transact(code, d, r, 0);
            r.readException();
            return r.readInt() != 0;
        } catch (Throwable t) {
            Log.w(TAG, "transact(" + code + ") failed: " + t);
            return false;
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    /** void 方法：transact 成功即视为成功（没法看返回值）。 */
    private static boolean voidCall(IBinder b, String desc, int code) {
        if (b == null) return false;
        Parcel d = begin(desc);
        Parcel r = Parcel.obtain();
        try {
            b.transact(code, d, r, 0);
            r.readException();
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "transact(" + code + ") failed: " + t);
            return false;
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    private static boolean oneWay(IBinder b, String desc, int code, IBinder callback) {
        Parcel d = begin(desc);
        try {
            d.writeStrongBinder(callback);
            b.transact(code, d, null, 0);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "register(" + code + ") failed: " + t);
            return false;
        } finally {
            d.recycle();
        }
    }

    /** 字段顺序与 RadioInfo.CREATOR 逐字对齐，见类注释。 */
    private static RadioInfo readRadioInfo(Parcel p) {
        if (p.readInt() == 0) return null;
        RadioInfo i = new RadioInfo();
        i.index = p.readLong();
        i.name = p.readString();
        i.band = p.readInt();
        i.freq = p.readDouble();
        i.stereo = p.readInt() != 0;
        i.effective = p.readInt() != 0;
        return i;
    }

    public static String bandName(int b) {
        switch (b) {
            case 1: return "AM1";
            case 2: return "AM2";
            case 3: return "FM1";
            case 4: return "FM2";
            case 5: return "FM3";
            default: return "";
        }
    }

    /* ---------------- 回调实现 ---------------- */

    /** IRadioStateListener：带完整 RadioInfo，信息最全，优先用它。 */
    private final class StateStub extends Binder {
        StateStub() {
            attachInterface(null, ST_DESC);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            try {
                data.enforceInterface(ST_DESC);
            } catch (Throwable ignored) {
            }
            try {
                if (code == 1) {
                    RadioInfo i = readRadioInfo(data);
                    if (i != null) commit(i.band, i.freq, i.stereo, i.index, i.name);
                } else if (code == 2) {
                    RadioInfo i = readRadioInfo(data);
                    if (i != null) {
                        data.readInt();   // 预设写入标志，卡片用不到
                        commit(i.band, i.freq, i.stereo, i.index, i.name);
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "state callback parse failed code=" + code + " : " + t);
            }
            return true;
        }
    }

    /**
     * IRadioCallback：更细的推送（频率 + 两个布尔），实测比 StateListener 更早到。
     * 这里不解析名字和预设位（它不带），只补频率和立体声。
     */
    private final class CbStub extends Binder {
        CbStub() {
            attachInterface(null, CB_DESC);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            try {
                data.enforceInterface(CB_DESC);
            } catch (Throwable ignored) {
            }
            try {
                if (code == 1) {
                    int b = data.readInt();
                    double f = data.readDouble();
                    boolean z1 = data.readInt() != 0;   // 实测 = 立体声
                    data.readInt();                      // 实测恒 false，无用途
                    commit(b, f, z1, -1, null);
                }
                // code 2/3/4 = scanEnd / astEnd / autoSearchEnd，卡片不关心
            } catch (Throwable t) {
                Log.w(TAG, "radio callback parse failed code=" + code + " : " + t);
            }
            return true;
        }
    }

    /** 一份收音机状态快照。字段名与 autosdk 的 RadioInfo 对齐。 */
    public static final class RadioInfo {
        public long index = -1;
        public String name = "";
        public int band = -1;
        public double freq = -1;
        public boolean stereo;
        public boolean effective;

        public String bandText() {
            return bandName(band);
        }

        @Override
        public String toString() {
            return "band=" + bandName(band) + " freq=" + freq
                    + " stereo=" + stereo + " index=" + index + " name=" + name;
        }
    }
}
