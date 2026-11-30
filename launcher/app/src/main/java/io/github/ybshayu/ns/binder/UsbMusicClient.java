package io.github.ybshayu.ns.binder;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import io.github.ybshayu.ns.HsaeService;

/**
 * USB 音乐卡片数据+控制客户端。
 *
 * <p><b>设计要点：回调只写缓存，绝不主动通知。</b>
 * 实测 {@code onTrackProgress} <b>每秒推 2 次</b>，而项目里 notifyMusic 触发的是
 * 全量 refresh（nav+car+weather+music+dock…）。如果照蓝牙那套「回调就 notify」，
 * 等于每秒 2 次全量刷新，384MB 车机上会把导航拖死。<br>
 * 所以这里只把数据屯在字段里，由 DataHub 每秒 refresh 时来 <b>读</b>。零额外 binder 调用。
 *
 * <p><b>wire 协议（autosdk 反编译 + 实车探针验证）</b>：
 * <pre>
 * 服务   com.hsae.auto.IBINDER_USB_MUSIC_MANAGER
 * 接口   com.hsae.autosdk.usb.music.IUsbMusicManager
 *   transact(2)  getPlayState()   -> int      但实测不可信，见下
 *   transact(3)  getDuration()    -> long
 *   transact(4)  getPosition()    -> long
 *   transact(8)  prev()                       void
 *   transact(9)  next()                       void
 *   transact(11) getTrackName()   -> String
 *   transact(12) getAlbumName()   -> String
 *   transact(13) getArtistName()  -> String
 *   transact(23) registerUsbMusicListener(cb) one-way
 *   transact(24) unregisterUsbMusicListener(cb) one-way
 *   transact(30) isConnected()    -> boolean
 *   transact(32) play(boolean)                 ← 带一个 boolean 参数！
 *   transact(33) pause()                       void
 *
 * 回调   com.hsae.autosdk.usb.music.IUsbMusicListener
 *   code 2 onPlaybackStateChanged(int)
 *   code 3 onTrackProgress(long pos, long dur)
 *   code 5 syncUsbMusicInfo(index, name, artist, album, bitmap)
 *   code 7 syncUSBConnectionState(int)
 * </pre>
 *
 * <p><b>为什么不信 getPlayState / onPlaybackStateChanged</b>：实测
 * {@code getPlayState()=1} 的同时回调报 {@code state=0(STOPPED)}，而进度明明在走。
 * 所以「在不在播」改用<b>进度是否递增</b>判断：变了就是在播，连续 3 秒不变就算停了。
 */
public final class UsbMusicClient {

    private static final String TAG = "UsbMusicClient";

    private static final String DESC = "com.hsae.autosdk.usb.music.IUsbMusicManager";
    private static final String CB_DESC = "com.hsae.autosdk.usb.music.IUsbMusicListener";

    private static final int T_PLAY_STATE = 2;
    private static final int T_DURATION = 3;
    private static final int T_POSITION = 4;
    private static final int T_PREV = 8;
    private static final int T_NEXT = 9;
    private static final int T_TRACK = 11;
    private static final int T_ALBUM = 12;
    private static final int T_ARTIST = 13;
    private static final int T_REG = 23;
    private static final int T_UNREG = 24;
    private static final int T_IS_CONNECTED = 30;
    private static final int T_PLAY = 32;
    private static final int T_PAUSE = 33;
    private static final int T_SEEK = 26;

    /** 进度连续这么久没动，就认为停了。 */
    private static final long STALL_MS = 3000;

    private final IBinder svc;
    private final CbStub cb = new CbStub();
    private boolean registered;

    /* ---- 缓存：全部由回调写，DataHub 每秒读 ---- */
    private volatile String track = "";
    private volatile String artist = "";
    private volatile String album = "";
    private volatile long duration;
    private volatile long position;
    private volatile boolean connected;
    private volatile boolean playing;

    private long lastPos = -1;
    private long lastPosChangeAt;

    private UsbMusicClient(IBinder b) {
        this.svc = b;
    }

    public static UsbMusicClient connect() {
        IBinder b = HsaeService.get(HsaeService.USB_MUSIC_MANAGER);
        if (b == null) return null;
        return new UsbMusicClient(b);
    }

    public boolean hasService() {
        return svc != null;
    }

    /* ---------------- 注册 ---------------- */

    public boolean register() {
        if (svc == null || registered) return false;
        Parcel d = begin(DESC);
        try {
            d.writeStrongBinder(cb);
            svc.transact(T_REG, d, null, 0);
            registered = true;
            Log.i(TAG, "registerUsbMusicListener -> ok");
        } catch (Throwable t) {
            Log.w(TAG, "register failed: " + t);
            return false;
        } finally {
            d.recycle();
        }
        // 注册后拉一次快照，否则要等到下一首歌才有数据
        connected = boolCall(T_IS_CONNECTED);
        track = safeString(T_TRACK, track);
        artist = safeString(T_ARTIST, artist);
        album = safeString(T_ALBUM, album);
        duration = longCall(T_DURATION, duration);
        position = longCall(T_POSITION, position);
        lastPos = position;
        lastPosChangeAt = SystemClock.elapsedRealtime();
        return true;
    }

    public void unregister() {
        if (svc == null || !registered) return;
        Parcel d = begin(DESC);
        try {
            d.writeStrongBinder(cb);
            svc.transact(T_UNREG, d, null, 0);
            registered = false;
        } catch (Throwable t) {
            Log.w(TAG, "unregister failed: " + t);
        } finally {
            d.recycle();
        }
    }

    /* ---------------- 控制（和蓝牙同构：一次 transact） ---------------- */

    /** 上一首。无参 void。 */
    public void prev() {
        if (svc == null) return;
        Parcel d = begin(DESC);
        try {
            svc.transact(T_PREV, d, null, 0);
        } catch (Throwable t) {
            Log.w(TAG, "prev failed: " + t);
        } finally {
            d.recycle();
        }
    }

    /** 下一首。无参 void。 */
    public void next() {
        if (svc == null) return;
        Parcel d = begin(DESC);
        try {
            svc.transact(T_NEXT, d, null, 0);
        } catch (Throwable t) {
            Log.w(TAG, "next failed: " + t);
        } finally {
            d.recycle();
        }
    }

    /** 播放。注意 AIDL 是 {@code play(boolean)}，必须带一个 int 参数。 */
    public void play() {
        if (svc == null) return;
        Parcel d = begin(DESC);
        Parcel r = Parcel.obtain();
        try {
            d.writeInt(1);          // boolean true
            svc.transact(T_PLAY, d, r, 0);
            r.readException();
        } catch (Throwable t) {
            Log.w(TAG, "play failed: " + t);
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    /** 暂停。无参 void。 */
    public void pause() {
        if (svc == null) return;
        Parcel d = begin(DESC);
        try {
            svc.transact(T_PAUSE, d, null, 0);
        } catch (Throwable t) {
            Log.w(TAG, "pause failed: " + t);
        } finally {
            d.recycle();
        }
    }

    /** 跳到指定位置。AIDL 是 {@code long seek(long)}，带一个 long 参数。 */
    public void seek(long posMs) {
        if (svc == null) return;
        Parcel d = begin(DESC);
        Parcel r = Parcel.obtain();
        try {
            d.writeLong(posMs);
            svc.transact(T_SEEK, d, r, 0);
            r.readException();
            r.readLong();
            position = posMs;
            lastPos = posMs;
            lastPosChangeAt = SystemClock.elapsedRealtime();
        } catch (Throwable t) {
            Log.w(TAG, "seek failed: " + t);
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    /* ---------------- 给 DataHub 读的缓存 ---------------- */

    public String track() {
        return track == null ? "" : track;
    }

    public String artist() {
        return artist == null ? "" : artist;
    }

    public String album() {
        return album == null ? "" : album;
    }

    public long durationMs() {
        return duration;
    }

    public long positionMs() {
        return position;
    }

    /** 已播秒数。进度是回调推的真实值，不用像蓝牙那样自己估算。 */
    public int positionSec() {
        if (duration <= 0) return 0;
        long p = position;
        if (p < 0) p = 0;
        if (p > duration) p = duration;
        return (int) (p / 1000L);
    }

    public int durationSec() {
        return duration > 0 ? (int) (duration / 1000L) : 0;
    }

    public boolean isConnected() {
        return connected;
    }

    /** 用法见类注释：靠进度递增判断，不信 state。 */
    public boolean isPlaying() {
        return playing;
    }

    public boolean hasData() {
        return track != null && track.length() > 0;
    }

    /** 每秒由 DataHub 调一次，用来在「进度停止递增」时把 playing 落下。 */
    public void tick() {
        if (playing && lastPosChangeAt > 0
                && SystemClock.elapsedRealtime() - lastPosChangeAt > STALL_MS) {
            playing = false;
        }
    }

    public void dump() {
        Log.i(TAG, "binder=" + (svc != null) + " connected=" + connected
                + " playing=" + playing + " track=" + track
                + " pos=" + position + "/" + duration);
    }

    /* ---------------- Parcel 底层 ---------------- */

    private static Parcel begin(String desc) {
        Parcel p = Parcel.obtain();
        p.writeInterfaceToken(desc);
        return p;
    }

    private boolean boolCall(int code) {
        if (svc == null) return false;
        Parcel d = begin(DESC);
        Parcel r = Parcel.obtain();
        try {
            svc.transact(code, d, r, 0);
            r.readException();
            return r.readInt() != 0;
        } catch (Throwable t) {
            return false;
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    private long longCall(int code, long def) {
        if (svc == null) return def;
        Parcel d = begin(DESC);
        Parcel r = Parcel.obtain();
        try {
            svc.transact(code, d, r, 0);
            r.readException();
            return r.readLong();
        } catch (Throwable t) {
            return def;
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    private String safeString(int code, String def) {
        if (svc == null) return def;
        Parcel d = begin(DESC);
        Parcel r = Parcel.obtain();
        try {
            svc.transact(code, d, r, 0);
            r.readException();
            String s = r.readString();
            return s == null ? def : s;
        } catch (Throwable t) {
            return def;
        } finally {
            r.recycle();
            d.recycle();
        }
    }

    /* ---------------- 回调：只写缓存 ---------------- */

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
                switch (code) {
                    case 2: {
                        // onPlaybackStateChanged：数值实测不可靠，只能当"可能变了"的提示
                        data.readInt();
                        break;
                    }
                    case 3: {
                        // onTrackProgress：每秒 2 次，只更新缓存，绝不 notify
                        long pos = data.readLong();
                        long dur = data.readLong();
                        long now = SystemClock.elapsedRealtime();
                        if (pos != lastPos) {
                            lastPos = pos;
                            lastPosChangeAt = now;
                            playing = true;
                        }
                        position = pos;
                        if (dur > 0) duration = dur;
                        break;
                    }
                    case 5: {
                        // syncUsbMusicInfo：曲目变了
                        if (data.readInt() == 0) break;
                        data.readLong();                       // index
                        String n = data.readString();
                        String ar = data.readString();
                        String al = data.readString();
                        // 封面 Bitmap 这里不取（实测恒 null），但要读掉，否则 Parcel 位置错
                        data.readParcelable(android.graphics.Bitmap.class.getClassLoader());
                        track = n == null ? "" : n;
                        artist = ar == null ? "" : ar;
                        album = al == null ? "" : al;
                        position = 0;
                        lastPos = 0;
                        lastPosChangeAt = SystemClock.elapsedRealtime();
                        playing = true;
                        break;
                    }
                    case 7: {
                        connected = data.readInt() != 0;
                        break;
                    }
                    default:
                        break;
                }
            } catch (Throwable t) {
                Log.w(TAG, "callback parse failed code=" + code + " : " + t);
            }
            if (reply != null) {
                try {
                    reply.writeNoException();
                } catch (Throwable ignored) {
                }
            }
            return true;
        }
    }
}
