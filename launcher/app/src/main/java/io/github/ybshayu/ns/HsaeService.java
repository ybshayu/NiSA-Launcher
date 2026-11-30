package io.github.ybshayu.ns;

import android.os.IBinder;
import android.util.Log;

import java.lang.reflect.Method;

/**
 * Access to HSAE's system Binder services.
 *
 * All HSAE services are registered in the Android ServiceManager under
 * "com.hsae.auto.IBINDER_*" names. android.os.ServiceManager is a hidden API,
 * so we reach it by reflection (a single, stable call site).
 *
 * Once we hold the raw IBinder we talk the AIDL protocol ourselves
 * (see VehicleClient / AirClient), so this app needs no compile-time or
 * runtime dependency on autosdk.jar - which lives in /system/framework and is
 * NOT visible to a normal third-party app ClassLoader.
 */
public final class HsaeService {

    private static final String TAG = "HsaeService";

    // ---- Service names recovered from the firmware ----
    public static final String VEHICLE = "com.hsae.auto.IBINDER_VEHICLE";
    public static final String AIR = "com.hsae.auto.IBINDER_AIR";
    public static final String AIR_MANAGER = "com.hsae.auto.IBINDER_AIR_MANAGER";
    public static final String HMI = "com.hsae.auto.IBINDER_HMI";
    public static final String TOUCHKEY = "com.hsae.auto.IBINDER_TOUCHKEY";
    public static final String SOURCE = "com.hsae.auto.IBINDER_SOURCE";
    public static final String RADIO = "com.hsae.auto.IBINDER_RADIO";
    public static final String RADIO_MANAGER = "com.hsae.auto.IBINDER_RADIO_MANAGER";
    public static final String SERVER = "com.hsae.auto.IBINDER_SERVER";
    public static final String SETTINGS = "com.hsae.auto.IBINDER_SETTINGS";
    public static final String SETTINGS_MANAGER = "com.hsae.auto.IBINDER_SETTINGS_MANAGER";
    public static final String REVERSE = "com.hsae.auto.IBINDER_REVERSE";
    public static final String REVERSING_MANAGER = "com.hsae.auto.IBINDER_REVERSING_MANAGER";
    public static final String BT_MUSIC_MANAGER = "com.hsae.auto.IBINDER_BT_MUSIC_MANAGER";
    public static final String BT_PHONE_MANAGER = "com.hsae.auto.IBINDER_BT_PHONE_MANAGER";
    public static final String BT_CONTACTS_MANAGER = "com.hsae.auto.IBINDER_BT_CONTACTS_MANAGER";
    public static final String DIAGNOSE = "com.hsae.auto.IBINDER_DIAGNOSE";
    public static final String DIAGNOSE_MANAGER = "com.hsae.auto.IBINDER_DIAGNOSE_MANAGER";
    public static final String POPUP = "com.hsae.auto.IBINDER_POPUP";
    public static final String POPUPMANAGER = "com.hsae.auto.IBINDER_POPUPMANAGER";
    public static final String SOC = "com.hsae.auto.IBINDER_SOC";
    public static final String CARLIFE_MANAGER = "com.hsae.auto.IBINDER_CARLIFE_MANAGER";
    public static final String CARPLAY_MANAGER = "com.hsae.auto.IBINDER_CARPLAY_MANAGER";
    public static final String IPOD_MANAGER = "com.hsae.auto.IBINDER_IPOD_MANAGER";
    public static final String KAOLA_MANAGER = "com.hsae.auto.IBINDER_KAOLA_MANAGER";
    public static final String KUWO_MANAGER = "com.hsae.auto.IBINDER_KUWO_MANAGER";
    public static final String USB_MUSIC_MANAGER = "com.hsae.auto.IBINDER_USB_MUSIC_MANAGER";
    public static final String USB_VIDEO_MANAGER = "com.hsae.auto.IBINDER_USB_VIDEO_MANAGER";
    public static final String USER_BEHAVIOR_MANAGER = "com.hsae.auto.IBINDER_USER_BEHAVIOR_MANAGER";
    public static final String VOICE_MANAGER = "com.hsae.auto.IBINDER_VOICE_MANAGER";

    /** All known services, probed by the built-in self-test. */
    public static final String[] ALL = {
            VEHICLE, AIR, AIR_MANAGER, HMI, TOUCHKEY, SOURCE, RADIO, RADIO_MANAGER,
            SERVER, SETTINGS, SETTINGS_MANAGER, REVERSE, REVERSING_MANAGER,
            BT_MUSIC_MANAGER, BT_PHONE_MANAGER, BT_CONTACTS_MANAGER,
            DIAGNOSE, DIAGNOSE_MANAGER, POPUP, POPUPMANAGER, SOC,
            CARLIFE_MANAGER, CARPLAY_MANAGER, IPOD_MANAGER, KAOLA_MANAGER,
            KUWO_MANAGER, USB_MUSIC_MANAGER, USB_VIDEO_MANAGER,
            USER_BEHAVIOR_MANAGER, VOICE_MANAGER
    };

    private static Method sGetService;

    static {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            sGetService = sm.getMethod("getService", String.class);
        } catch (Throwable t) {
            Log.w(TAG, "ServiceManager unavailable: " + t);
            sGetService = null;
        }
    }

    private HsaeService() {
    }

    public static boolean isSupported() {
        return sGetService != null;
    }

    /** Returns the raw IBinder for a service name, or null. */
    public static IBinder get(String name) {
        if (sGetService == null) return null;
        try {
            Object o = sGetService.invoke(null, name);
            return (IBinder) o;
        } catch (Throwable t) {
            Log.w(TAG, "getService(" + name + ") failed: " + t);
            return null;
        }
    }

    /** True when the service exists and its binder is alive. */
    public static boolean isAlive(String name) {
        IBinder b = get(name);
        if (b == null) return false;
        try {
            return b.isBinderAlive() && b.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }
}
