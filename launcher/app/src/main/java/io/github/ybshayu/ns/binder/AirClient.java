package io.github.ybshayu.ns.binder;

import io.github.ybshayu.ns.HsaeService;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Hand-rolled AIDL client for com.hsae.autosdk.air.IAir.
 *
 * Service:  ServiceManager.getService("com.hsae.auto.IBINDER_AIR")
 * Wire:     com.hsae.autosdk.air.IAir
 * Callback: com.hsae.autosdk.air.IAirCallback
 *
 * Note: unlike IVehicle, registerAirCallback() takes NO authorisation key,
 * so air conditioning is fully usable from a third-party launcher.
 *
 * Wind speed is read-only over this interface - AirManager.setWindSpeed()
 * exists internally but is not exported through the AIDL surface, so the UI
 * shows the current level and drives changes through AUTO mode instead.
 */
public final class AirClient {

    private static final String TAG = "AirClient";
    private static final String DESCRIPTOR = "com.hsae.autosdk.air.IAir";
    private static final String CB_DESCRIPTOR = "com.hsae.autosdk.air.IAirCallback";

    private static final int T_GET_PROJECT_INFO = 4;
    private static final int T_SET_BLEW_FACE = 6;
    private static final int T_SET_BLEW_FOOT_DEFROST = 7;
    private static final int T_SET_BLEW_FACE_FOOT = 8;
    private static final int T_SET_BLEW_FOOT = 9;
    private static final int T_SET_ON_OFF = 10;
    private static final int T_GET_AIR_AMPLIFIER = 11;
    private static final int T_SET_MAX_AC = 12;
    private static final int T_GET_MAX_AC = 13;
    private static final int T_SET_AC = 14;
    private static final int T_GET_AC = 15;
    private static final int T_SET_TEMP_ONE_STEP = 16;
    private static final int T_SET_LEFT_TEMP = 17;
    private static final int T_GET_LEFT_TEMP = 18;
    private static final int T_SET_RIGHT_TEMP = 19;
    private static final int T_GET_RIGHT_TEMP = 20;
    private static final int T_SET_INTERNAL_RECYCLE = 21;
    private static final int T_GET_INTERNAL_RECYCLE = 22;
    private static final int T_SET_OUTER_CIRCULATION = 23;
    private static final int T_GET_OUTER_CIRCULATION = 24;
    private static final int T_SET_FRONT_DEFROST = 25;
    private static final int T_GET_FRONT_DEFROST = 26;
    private static final int T_SET_REAR_DEFROST = 27;
    private static final int T_GET_REAR_DEFROST = 28;
    private static final int T_SET_MODE_EX = 30;
    private static final int T_GET_MODE = 31;
    private static final int T_GET_WIND_SPEED = 32;
    private static final int T_GET_DUAL = 35;
    private static final int T_SET_DUAL = 36;
    private static final int T_IS_CONNECTED = 37;
    private static final int T_REGISTER_CALLBACK = 38;
    private static final int T_SET_TEMP_BY_VOICE = 40;
    private static final int T_GET_AUTO_MODE = 42;
    private static final int T_SET_AUTO_MODE = 43;
    private static final int T_GET_PANEL_TYPE = 44;

    // IAirCallback transaction codes
    private static final int CB_MAX_AC = 1;
    private static final int CB_AC = 2;
    private static final int CB_INTERNAL_RECYCLE = 3;
    private static final int CB_OUTER_CIRCULATION = 4;
    private static final int CB_DUAL = 5;
    private static final int CB_MODE = 6;
    private static final int CB_AIR_AMPLIFIER = 7;
    private static final int CB_FRONT_DEFROST = 8;
    private static final int CB_REAR_DEFROST = 9;
    private static final int CB_DISPLAY_STATUS = 10;
    private static final int CB_WIND_SPEED = 11;
    private static final int CB_LEFT_TEMP = 12;
    private static final int CB_RIGHT_TEMP = 13;
    private static final int CB_UPGRADE_STATE = 14;
    private static final int CB_SOFTWARE_VERSION = 15;
    private static final int CB_AIR_CONNECTED = 16;
    private static final int CB_AUTO_STATUS = 17;

    public static final class AirData {
        public boolean connected;
        public boolean onOff;
        public boolean ac;
        public boolean maxAc;
        public boolean auto;
        public boolean dual;
        public boolean internalRecycle;
        public boolean outerCirculation;
        public boolean frontDefrost;
        public boolean rearDefrost;
        public int leftTemp;      // raw HSAE units (typically tenths of a degree)
        public int rightTemp;
        public int windSpeed;     // 0=off 1..7
        public int mode;          // 0=face 1=face+foot 2=foot 3=foot+defrost
        public int panelType;     // 1=electric 2=auto
    }

    public interface Callback {
        void onAirData(AirData d);
    }

    private final IBinder remote;
    private final AirData data = new AirData();
    private Callback callback;
    private final CallbackStub stub = new CallbackStub();

    private AirClient(IBinder remote) {
        this.remote = remote;
    }

    public static AirClient connect() {
        IBinder b = HsaeService.get(HsaeService.AIR);
        if (b == null) return null;
        return new AirClient(b);
    }

    public AirData getData() {
        return data;
    }

    public void setCallback(Callback cb) {
        this.callback = cb;
    }

    public boolean register() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            remote.transact(T_REGISTER_CALLBACK, data, reply, 0);
            reply.readException();
            Log.i(TAG, "registerAirCallback ok");
            refresh();
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "registerAirCallback failed: " + t);
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    /** Pull every readable value once - cheap, and safe to call from the UI thread. */
    public void refresh() {
        data.connected = getBoolean(T_IS_CONNECTED, false);
        data.ac = getBoolean(T_GET_AC, false);
        data.maxAc = getBoolean(T_GET_MAX_AC, false);
        data.auto = getBoolean(T_GET_AUTO_MODE, false);
        data.dual = getBoolean(T_GET_DUAL, false);
        data.internalRecycle = getBoolean(T_GET_INTERNAL_RECYCLE, false);
        data.outerCirculation = getBoolean(T_GET_OUTER_CIRCULATION, false);
        data.frontDefrost = getBoolean(T_GET_FRONT_DEFROST, false);
        data.rearDefrost = getBoolean(T_GET_REAR_DEFROST, false);
        data.leftTemp = getInt(T_GET_LEFT_TEMP, -1);
        data.rightTemp = getInt(T_GET_RIGHT_TEMP, -1);
        data.windSpeed = getInt(T_GET_WIND_SPEED, 0);
        data.mode = getInt(T_GET_MODE, 0);
        data.panelType = getInt(T_GET_PANEL_TYPE, 0);
        data.onOff = data.windSpeed > 0;
    }

    // ---- write side ----

    public void setOnOff(boolean on) {
        sendBoolean(T_SET_ON_OFF, on);
        data.onOff = on;
    }

    public void setAc(boolean on) {
        sendBoolean(T_SET_AC, on);
        data.ac = on;
    }

    public void setAutoMode(boolean on) {
        sendBoolean(T_SET_AUTO_MODE, on);
        data.auto = on;
    }

    public void setDual(boolean on) {
        sendBoolean(T_SET_DUAL, on);
        data.dual = on;
    }

    public void setInternalRecycle(boolean on) {
        sendBoolean(T_SET_INTERNAL_RECYCLE, on);
        data.internalRecycle = on;
    }

    public void setOuterCirculation(boolean on) {
        sendBoolean(T_SET_OUTER_CIRCULATION, on);
        data.outerCirculation = on;
    }

    public void setFrontDefrost(boolean on) {
        sendBoolean(T_SET_FRONT_DEFROST, on);
        data.frontDefrost = on;
    }

    public void setRearDefrost(boolean on) {
        sendBoolean(T_SET_REAR_DEFROST, on);
        data.rearDefrost = on;
    }

    public void setMaxAc(boolean on) {
        sendBoolean(T_SET_MAX_AC, on);
        data.maxAc = on;
    }

    public void setMode(int mode) {
        sendInt(T_SET_MODE_EX, mode);
        data.mode = mode;
    }

    public void setLeftTemperature(int tenthDegree) {
        sendInt(T_SET_LEFT_TEMP, tenthDegree);
        data.leftTemp = tenthDegree;
    }

    public void setRightTemperature(int tenthDegree) {
        sendInt(T_SET_RIGHT_TEMP, tenthDegree);
        data.rightTemp = tenthDegree;
    }

    /** @param direction 0 = left/driver, 1 = right/passenger */
    public void stepTemperature(int direction, boolean increment) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(direction);
            data.writeInt(increment ? 1 : 0);
            remote.transact(T_SET_TEMP_ONE_STEP, data, reply, 0);
            reply.readException();
        } catch (Throwable t) {
            Log.w(TAG, "setTemperatureOneStep failed: " + t);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    // ---- low level ----

    private void sendBoolean(int code, boolean value) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(value ? 1 : 0);
            remote.transact(code, data, reply, 0);
            reply.readException();
        } catch (Throwable t) {
            Log.w(TAG, "sendBoolean(" + code + ") failed: " + t);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void sendInt(int code, int value) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(value);
            remote.transact(code, data, reply, 0);
            reply.readException();
        } catch (Throwable t) {
            Log.w(TAG, "sendInt(" + code + ") failed: " + t);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean getBoolean(int code, boolean def) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } catch (Throwable t) {
            return def;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private int getInt(int code, int def) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt();
        } catch (Throwable t) {
            return def;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    /** Formats HSAE raw temperature to something displayable. */
    public static String formatTemp(int raw) {
        if (raw <= 0) return "--";
        // Observed HSAE encoding: 175 -> 17.5C, 320 -> 32.0C
        if (raw > 100) {
            float c = raw / 10.0f;
            return String.format("%.1f", c);
        }
        return String.valueOf(raw);
    }

    private final class CallbackStub extends Binder {
        CallbackStub() {
            attachInterface(null, CB_DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code >= CB_MAX_AC && code <= CB_AUTO_STATUS) {
                try {
                    data.enforceInterface(CB_DESCRIPTOR);
                } catch (Throwable ignored) {
                }
                try {
                    dispatch(code, data);
                } catch (Throwable t) {
                    Log.w(TAG, "dispatch error code=" + code + " " + t);
                }
                if (reply != null) {
                    try {
                        reply.writeNoException();
                    } catch (Throwable ignored) {
                    }
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }

        private void dispatch(int code, Parcel p) {
            switch (code) {
                case CB_AC:
                    data.ac = p.readInt() != 0;
                    break;
                case CB_MAX_AC:
                    data.maxAc = p.readInt() != 0;
                    break;
                case CB_INTERNAL_RECYCLE:
                    data.internalRecycle = p.readInt() != 0;
                    break;
                case CB_OUTER_CIRCULATION:
                    data.outerCirculation = p.readInt() != 0;
                    break;
                case CB_DUAL:
                    data.dual = p.readInt() != 0;
                    break;
                case CB_MODE:
                    data.mode = p.readInt();
                    break;
                case CB_AIR_AMPLIFIER:
                    p.readInt();
                    break;
                case CB_FRONT_DEFROST:
                    data.frontDefrost = p.readInt() != 0;
                    break;
                case CB_REAR_DEFROST:
                    data.rearDefrost = p.readInt() != 0;
                    break;
                case CB_DISPLAY_STATUS:
                    data.onOff = p.readInt() != 0;
                    break;
                case CB_WIND_SPEED:
                    data.windSpeed = p.readInt();
                    data.onOff = data.windSpeed > 0;
                    break;
                case CB_LEFT_TEMP:
                    data.leftTemp = p.readInt();
                    break;
                case CB_RIGHT_TEMP:
                    data.rightTemp = p.readInt();
                    break;
                case CB_AUTO_STATUS:
                    data.auto = p.readInt() != 0;
                    break;
                case CB_AIR_CONNECTED:
                    data.connected = p.readInt() != 0;
                    break;
                default:
                    break;
            }
            if (callback != null) callback.onAirData(data);
        }
    }
}
