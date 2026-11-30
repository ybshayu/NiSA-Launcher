package io.github.ybshayu.ns.data;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;

/**
 * 车头航向（度，正北 0、顺时针），供极简页指南针使用。
 *
 * <p>为什么需要它：高德 10001 帧里的 {@code CAR_DIRECTION} 在实际车机/模拟导航里
 * **经常不带**（实测全程为 -1），只靠它指南针会永远指北。参考桌面桌面的指南针来自
 * 它自己的 GPS 服务（{@code manage/r/q}），这里用系统 {@link LocationManager}
 * 做同样的事：取 GPS 定位的 bearing。
 *
 * <p>只在 Activity 可见时注册（{@link #start}/{@link #stop}），1 秒一次、不要求位移。
 * 没有 GPS 或没定位时 {@link #bearing()} 返回 -1，调用方回落到高德字段/正北。
 */
public final class Heading {

    private static volatile float bearing = -1f;
    private static LocationManager lm;
    private static LocationListener listener;

    private Heading() {
    }

    public static void start(Context c) {
        if (c == null || lm != null) return;
        try {
            lm = (LocationManager) c.getApplicationContext()
                    .getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return;
            if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm = null;
                return;
            }
            listener = new LocationListener() {
                public void onLocationChanged(Location l) {
                    if (l != null && l.hasBearing()) bearing = l.getBearing();
                }

                public void onStatusChanged(String p, int s, Bundle b) {
                }

                public void onProviderEnabled(String p) {
                }

                public void onProviderDisabled(String p) {
                    bearing = -1f;
                }
            };
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener);
        } catch (Throwable t) {
            /* 没有定位权限/没有 GPS：静默降级 */
            lm = null;
            listener = null;
        }
    }

    public static void stop() {
        try {
            if (lm != null && listener != null) lm.removeUpdates(listener);
        } catch (Throwable ignored) {
        }
        lm = null;
        listener = null;
    }

    /** 最近一次 GPS 航向（度）；未知返回 -1。 */
    public static float bearing() {
        return bearing;
    }
}
