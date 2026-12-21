package io.github.ybshayu.ns.binder;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Hand-rolled client for com.hsae.auto.IBINDER_DIAGNOSE.
 *
 * Wire protocol of the HSAE autosdk service:
 *   Service:    ServiceManager.getService("com.hsae.auto.IBINDER_DIAGNOSE")
 *   Interface:  com.hsae.autosdk.diagnose.IDiagnose
 *     transact(1)  getVehicleSignals() -> VehicleSignals or null
 *     transact(2)  getVehicleNotes()   -> VehicleNotes or null
 *     transact(9)  registerDiagnoseCallback(cb)
 *     transact(10) unregisterDiagnoseCallback(cb)
 *
 * VehicleSignals parcel field order (from its readFromParcel):
 *   speed, lights, reverse, pkb, EQpin(String), cameraType(String),
 *   flDoor, frDoor, rlDoor, rrDoor, backDoor,
 *   4 × int 胎压（FL, FR, RL, RR；v2.5.2 一度只读不存，现按胎压卡需求恢复保存）,
 *   turnLight, mainSeatbelt, subSeatbelt, acc, productTypeMcu, productTypeBsp
 *
 * <p><b>警告</b>：这 4 个 int 必须照旧读满，少读一个后面所有字段整体错位。
 *
 * Callback com.hsae.autosdk.diagnose.IDiagnoseCallback:
 *   code 18 = onVehicleSignalsResponse(VehicleSignals)
 *   code 11..17 = steering wheel keys (int -> down):
 *     11 Source, 12 SeekUp, 13 SeekDown, 14 TelOn,
 *     15 TelOff, 16 VolumeDown, 17 VolumeUp
 */
public final class DiagnoseClient {

    private static final String TAG = "DiagnoseClient";
    private static final String DESCRIPTOR = "com.hsae.autosdk.diagnose.IDiagnose";
    private static final String CB_DESCRIPTOR = "com.hsae.autosdk.diagnose.IDiagnoseCallback";

    private static final int T_GET_SIGNALS = 1;
    private static final int T_REGISTER = 9;
    private static final int T_UNREGISTER = 10;

    // callback codes -> HMI-equivalent key codes (KeyDefs space)
    public static final int CB_SOURCE = 11;
    public static final int CB_SEEK_UP = 12;
    public static final int CB_SEEK_DOWN = 13;
    public static final int CB_TEL_ON = 14;
    public static final int CB_TEL_OFF = 15;
    public static final int CB_VOL_DOWN = 16;
    public static final int CB_VOL_UP = 17;
    public static final int CB_SIGNALS = 18;

    /** Raw snapshot, all ints as delivered by the bus (-1 = unknown). */
    public static final class Signals {
        public int speed = -1, lights = -1, reverse, pkb = -1;
        public String eqPin = "", cameraType = "";
        public int flDoor = -1, frDoor = -1, rlDoor = -1, rrDoor = -1, backDoor = -1;
        /* 胎压 4 个 int：FL, FR, RL, RR。v2.5.2 曾按用户要求"读掉就丢"，
         * 现在卡片页要显示胎压，改成正常保存（字段顺序绝不能动，见类注释）。 */
        public int tpFL = -1, tpFR = -1, tpRL = -1, tpRR = -1;
        public int turnLight = -1, mainSeatbelt = -1, subSeatbelt = -1, acc = -1;
        public int productTypeMcu = -2, productTypeBsp = -1;

        @Override
        public String toString() {
            return "speed=" + speed + " lights=" + lights + " pkb=" + pkb
                    + " doors=" + flDoor + "/" + frDoor + "/" + rlDoor + "/" + rrDoor
                    + "/" + backDoor
                    + " tp=" + tpFL + "/" + tpFR + "/" + tpRL + "/" + tpRR
                    + " turn=" + turnLight + " acc=" + acc;
        }
    }

    public interface Listener {
        void onSignals(Signals s);

        /** Steering wheel key via the diagnose channel. code = HMI keycode. */
        void onDiagKey(int hmiKeyCode, boolean down);
    }

    private final IBinder remote;
    private final Listener listener;
    private final CallbackStub stub = new CallbackStub();
    private boolean registered;

    private DiagnoseClient(IBinder remote, Listener listener) {
        this.remote = remote;
        this.listener = listener;
    }

    public static DiagnoseClient connect(Listener listener) {
        IBinder b = io.github.ybshayu.ns.HsaeService.get(
                io.github.ybshayu.ns.HsaeService.DIAGNOSE);
        if (b == null) return null;
        return new DiagnoseClient(b, listener);
    }

    public boolean register() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            remote.transact(T_REGISTER, data, reply, 0);
            reply.readException();
            registered = true;
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "register failed: " + t);
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    public void unregister() {
        if (!registered) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            remote.transact(T_UNREGISTER, data, reply, 0);
            reply.readException();
        } catch (Throwable ignored) {
        } finally {
            reply.recycle();
            data.recycle();
        }
        registered = false;
    }

    /** One-shot snapshot pull (safe to call periodically). */
    public Signals getVehicleSignals() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(T_GET_SIGNALS, data, reply, 0);
            reply.readException();
            if (reply.readInt() == 0) return null;
            return readSignals(reply);
        } catch (Throwable t) {
            return null;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static Signals readSignals(Parcel p) {
        Signals s = new Signals();
        s.speed = p.readInt();
        s.lights = p.readInt();
        s.reverse = p.readInt();
        s.pkb = p.readInt();
        s.eqPin = p.readString();
        s.cameraType = p.readString();
        s.flDoor = p.readInt();
        s.frDoor = p.readInt();
        s.rlDoor = p.readInt();
        s.rrDoor = p.readInt();
        s.backDoor = p.readInt();
        /* 胎压 4 个 int，顺序 FL, FR, RL, RR（原 v2.5.2 的"只读不存"改回保存）。
         * 这四个位置千万不能少读，否则后面的 turnLight / 安全带 / ACC / 产品型号全部错位。 */
        s.tpFL = p.readInt();
        s.tpFR = p.readInt();
        s.tpRL = p.readInt();
        s.tpRR = p.readInt();
        s.turnLight = p.readInt();
        s.mainSeatbelt = p.readInt();
        s.subSeatbelt = p.readInt();
        s.acc = p.readInt();
        s.productTypeMcu = p.readInt();
        s.productTypeBsp = p.readInt();
        return s;
    }

    private final class CallbackStub extends Binder {
        CallbackStub() {
            attachInterface(null, CB_DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            try {
                data.enforceInterface(CB_DESCRIPTOR);
            } catch (Throwable ignored) {
            }
            try {
                if (code == CB_SIGNALS) {
                    if (data.readInt() != 0) {
                        listener.onSignals(readSignals(data));
                    }
                    return true;
                }
                int mapped = mapKey(code);
                if (mapped >= 0) {
                    boolean down = data.readInt() != 0;
                    listener.onDiagKey(mapped, down);
                    return true;
                }
            } catch (Throwable t) {
                Log.w(TAG, "callback error code=" + code + " " + t);
            }
            return super.onTransact(code, data, reply, flags);
        }
    }

    /** Diagnose callback code -> KeyDefs HMI keycode, -1 if not a key. */
    private static int mapKey(int cbCode) {
        switch (cbCode) {
            case CB_SOURCE: return 60;
            case CB_SEEK_UP: return 4;
            case CB_SEEK_DOWN: return 8;
            case CB_TEL_ON: return 32;
            case CB_TEL_OFF: return 33;
            case CB_VOL_DOWN: return 17;
            case CB_VOL_UP: return 18;
            default: return -1;
        }
    }
}
