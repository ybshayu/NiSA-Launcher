package io.github.ybshayu.ns.binder;

import io.github.ybshayu.ns.AuthKey;
import io.github.ybshayu.ns.HsaeService;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Hand-rolled AIDL client for com.hsae.autosdk.vehicle.IVehicle.
 *
 * Why not just import the SDK: autosdk.jar sits in /system/framework and is not
 * on a third-party app's classpath. Instead of reflection-guessing class names
 * we speak the exact wire protocol recovered from the firmware, which is both
 * faster and immune to ClassLoader problems.
 *
 * Service:  ServiceManager.getService("com.hsae.auto.IBINDER_VEHICLE")
 * Wire:     com.hsae.autosdk.vehicle.IVehicle
 * Callback: com.hsae.autosdk.vehicle.IVehicleCallback
 */
public final class VehicleClient {

    private static final String TAG = "VehicleClient";
    private static final String DESCRIPTOR = "com.hsae.autosdk.vehicle.IVehicle";
    private static final String CB_DESCRIPTOR = "com.hsae.autosdk.vehicle.IVehicleCallback";

    // IVehicle transaction codes
    private static final int T_REGISTER = 1;
    private static final int T_UNREGISTER = 2;
    private static final int T_IS_SAFETY_LOCK = 3;
    private static final int T_IS_ACC_ON = 4;
    private static final int T_GET_VEHICLE_TYPE = 5;
    private static final int T_GET_KEY_LEAVE = 6;
    private static final int T_GET_PARK_STATE = 7;
    private static final int T_GET_DOOR_STATE = 8;
    private static final int T_GET_IGN_STATE = 9;
    private static final int T_GET_SAFT_BELT = 10;
    private static final int T_GET_SPEED = 12;
    private static final int T_GET_TURN_LIGHT = 13;
    private static final int T_GET_PRODUCT_TYPE_MCU = 14;

    // IVehicleCallback transaction codes
    private static final int CB_HYDRAULIC_OIL = 1;
    private static final int CB_ENGINE = 2;
    private static final int CB_VDC = 3;
    private static final int CB_EPS = 4;
    private static final int CB_ABS = 5;
    private static final int CB_LANE_WARNING = 6;
    private static final int CB_GEAR = 7;
    private static final int CB_SPEED_PULSE = 8;
    private static final int CB_STEER_ANGLE = 9;
    private static final int CB_REMAINING_OIL = 10;
    private static final int CB_AVG_FUEL = 11;
    private static final int CB_ENGINE_RPM = 12;
    private static final int CB_THROTTLE = 13;
    private static final int CB_BRAKE_FORCE = 14;
    private static final int CB_MILEAGE = 15;
    private static final int CB_TOTAL_MILEAGE = 16;
    private static final int CB_TURN_SIGNALS = 17;
    private static final int CB_ILL_STATE = 18;
    private static final int CB_WIPER = 19;
    private static final int CB_BATTERY = 20;
    private static final int CB_SPEED = 21;
    private static final int CB_SAFETY_BELT = 23;
    private static final int CB_IGN = 24;
    private static final int CB_STEER_SPEED = 25;
    private static final int CB_DOOR = 26;
    private static final int CB_PARKING = 27;
    private static final int CB_KEY_LEAVE = 28;
    private static final int CB_ACC = 29;

    /** Snapshot of everything the vehicle service has told us. */
    public static final class VehicleData {
        public int speed;              // km/h
        public int rpm;                // engine rpm
        public int fuelPercent;        // remaining fuel %
        public int avgFuel;            // average fuel consumption (x10 L/100km on most HSAE units)
        public int lowFuelWarning;
        public float mileage;          // trip mileage km
        public long totalMileage;      // odometer km
        public int batteryPercent;     // 12V battery level %
        public int gear;               // 0=P 1=R 2=N 3=D (HSAE encoding)
        public int parkState;          // getParkState()
        public int turnLight;          // 0 none 1 left 2 right
        public int wiper;
        public int throttle;           // %
        public int brakeForce;
        public float steerAngle;
        public boolean ign;            // ignition on
        public boolean acc;            // ACC on
        public boolean beamLight, highBeam, rearLight, frontFog;
        public boolean[] doors = new boolean[5]; // FL, FR, RL, RR, trunk
        public int[] saftBelt = new int[0];
        public boolean keyLeaveCar;
        public boolean illReceived;   // set when CB_ILL_STATE arrives

        /** Crude range estimate: fuel% * tank size / avg consumption. */
        public int estimateRangeKm() {
            if (avgFuel <= 0) return -1;
            float litres = (fuelPercent / 100.0f) * TANK_LITRES;
            float per100 = avgFuel / 10.0f;
            if (per100 <= 0) return -1;
            return (int) (litres / per100 * 100.0f);
        }

        /** Approximate battery voltage from charge percentage. */
        public float estimateVoltage() {
            // 11.8V at 0%, 14.4V while charging at 100%
            return 11.8f + (batteryPercent / 100.0f) * 2.6f;
        }

        private static final float TANK_LITRES = 65.0f; // NTDA3 J11 ~65L
    }

    /** Codes this car actually delivers (probe discovery). */
    public final java.util.Set<Integer> seenCodes = new java.util.HashSet<Integer>();

    public interface Callback {
        void onVehicleData(VehicleData d);
    }

    private final IBinder remote;
    private final VehicleData data = new VehicleData();
    private Callback callback;
    private final CallbackStub stub = new CallbackStub();
    private boolean registered = false;

    private VehicleClient(IBinder remote) {
        this.remote = remote;
    }

    public static VehicleClient connect() {
        IBinder b = HsaeService.get(HsaeService.VEHICLE);
        if (b == null) return null;
        return new VehicleClient(b);
    }

    public VehicleData getData() {
        return data;
    }

    public void setCallback(Callback cb) {
        this.callback = cb;
    }

    /**
     * Register for callbacks. Requires a valid key (see AuthKey).
     * @return true if AutoCore accepted the registration
     */
    public boolean register(String packageName) {
        if (remote == null) return false;
        String key = AuthKey.buildNeverExpire(packageName);
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        boolean ok = false;
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            data.writeString(packageName);
            data.writeString(key);
            remote.transact(T_REGISTER, data, reply, 0);
            reply.readException();
            ok = reply.readInt() != 0;
            registered = ok;
            Log.i(TAG, "registerVehicleCallback -> " + ok);
        } catch (RemoteException e) {
            Log.w(TAG, "register failed: " + e);
        } catch (Throwable t) {
            Log.w(TAG, "register failed: " + t);
        } finally {
            reply.recycle();
            data.recycle();
        }
        return ok;
    }

    public void unregister() {
        if (remote == null || !registered) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(stub);
            remote.transact(T_UNREGISTER, data, reply, 0);
            reply.readException();
            registered = false;
        } catch (Throwable t) {
            Log.w(TAG, "unregister failed: " + t);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    // ---- Polling getters (no key required) ----

    public int getSpeed() {
        return callInt(T_GET_SPEED, -1);
    }

    public boolean isAccOn() {
        return callBoolean(T_IS_ACC_ON, false);
    }

    public boolean getIgnState() {
        return callBoolean(T_GET_IGN_STATE, false);
    }

    public int getParkState() {
        return callInt(T_GET_PARK_STATE, -1);
    }

    public int getTurnLight() {
        return callInt(T_GET_TURN_LIGHT, 0);
    }

    public int getVehicleType() {
        return callInt(T_GET_VEHICLE_TYPE, -1);
    }

    public boolean[] getDoorState() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(T_GET_DOOR_STATE, data, reply, 0);
            reply.readException();
            return reply.createBooleanArray();
        } catch (Throwable t) {
            return new boolean[0];
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    public int[] getSaftBelt() {
        return callIntArray(T_GET_SAFT_BELT);
    }

    // ---- low level helpers ----

    private boolean callBoolean(int code, boolean def) {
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

    private int callInt(int code, int def) {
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

    private int[] callIntArray(int code) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            remote.transact(code, data, reply, 0);
            reply.readException();
            return reply.createIntArray();
        } catch (Throwable t) {
            return new int[0];
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    /**
     * Receives callbacks from AutoCore. AutoCore wraps our binder with
     * IVehicleCallback.Stub.asInterface(), so it will transact() to us with
     * the codes below after writing the CB_DESCRIPTOR token.
     */
    private final class CallbackStub extends Binder {
        CallbackStub() {
            attachInterface(null, CB_DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code >= CB_HYDRAULIC_OIL && code <= CB_ACC) {
                try {
                    data.enforceInterface(CB_DESCRIPTOR);
                } catch (Throwable ignored) {
                    // Some HSAE builds skip the token; keep parsing anyway.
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
            seenCodes.add(Integer.valueOf(code));
            switch (code) {
                case CB_SPEED:
                    data.speed = p.readInt();
                    break;
                case CB_ENGINE_RPM:
                    data.rpm = (int) p.readFloat();
                    break;
                case CB_REMAINING_OIL:
                    data.fuelPercent = p.readInt();
                    data.avgFuel = p.readInt();
                    data.lowFuelWarning = p.readInt();
                    p.readInt(); // lowFuelWarning2
                    break;
                case CB_MILEAGE:
                    data.mileage = p.readFloat();
                    break;
                case CB_TOTAL_MILEAGE:
                    data.totalMileage = p.readLong();
                    break;
                case CB_BATTERY:
                    data.batteryPercent = p.readInt();
                    break;
                case CB_GEAR:
                    data.gear = p.readInt();
                    break;
                case CB_PARKING:
                    data.parkState = p.readInt();
                    break;
                case CB_TURN_SIGNALS:
                    data.turnLight = p.readInt();
                    break;
                case CB_WIPER:
                    data.wiper = p.readInt();
                    break;
                case CB_THROTTLE:
                    data.throttle = p.readInt();
                    break;
                case CB_BRAKE_FORCE:
                    data.brakeForce = p.readInt();
                    break;
                case CB_STEER_ANGLE:
                    data.steerAngle = p.readFloat();
                    break;
                case CB_SPEED_PULSE:
                    p.readInt(); // raw pulse count, not needed
                    break;
                case CB_STEER_SPEED:
                    p.readInt();
                    p.readInt();
                    break;
                case CB_IGN:
                    data.ign = p.readInt() != 0;
                    break;
                case CB_ACC:
                    data.acc = p.readInt() != 0;
                    break;
                case CB_ILL_STATE:
                    data.beamLight = p.readInt() != 0;
                    data.highBeam = p.readInt() != 0;
                    data.rearLight = p.readInt() != 0;
                    data.frontFog = p.readInt() != 0;
                    data.illReceived = true;
                    break;
                case CB_DOOR: {
                    boolean[] d = new boolean[5];
                    for (int i = 0; i < 5; i++) d[i] = p.readInt() != 0;
                    data.doors = d;
                    break;
                }
                case CB_SAFETY_BELT:
                    data.saftBelt = new int[]{p.readInt(), p.readInt()};
                    break;
                case CB_KEY_LEAVE:
                    data.keyLeaveCar = p.readInt() != 0;
                    break;
                default:
                    break; // hydraulic oil / VDC / EPS / ABS / lane warning: unused
            }
            if (callback != null) callback.onVehicleData(data);
        }
    }
}

