package io.github.ybshayu.ns.data;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import android.net.wifi.WifiManager;
import android.os.Handler;

import java.lang.reflect.Method;
import java.util.List;

/**
 * WiFi / hotspot / Bluetooth state for the top status strip.
 *
 * On the car machine (API 19) setWifiEnabled and the setWifiApEnabled
 * reflection both work. On modern phones toggles may be refused by the
 * system - state still reads fine, writes just fail silently.
 *
 * The phone chip shows the connected A2DP device name; battery percentage is
 * a BT_PHONE_MANAGER feature on the car and stays "unknown" for now (M3).
 */
public final class ConnectivityProvider {

    private final DataHub hub;
    private final Handler main;
    private Context ctx;
    private WifiManager wifi;
    private BluetoothAdapter bt;
    private BluetoothA2dp a2dp;
    private BroadcastReceiver receiver;
    // v3.5.7: all refresh work runs on this single background thread. The
    // 20260918 watchdog stack caught WifiManager.getWifiApEnabledState (a
    // binder call) wedging the MAIN thread for 8 s - the poll used to run
    // refresh() straight on the main handler.
    private final java.util.concurrent.ExecutorService bg =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            bg.execute(new Runnable() {
                @Override
                public void run() {
                    refresh();
                }
            });
            main.postDelayed(this, 3000);
        }
    };

    public ConnectivityProvider(DataHub hub, Handler main) {
        this.hub = hub;
        this.main = main;
    }

    public void start() {
        ctx = VehicleProvider.AppCtx.get();
        if (ctx == null) return;
        try {
            wifi = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        } catch (Throwable ignored) {
        }
        try {
            bt = BluetoothAdapter.getDefaultAdapter();
        } catch (Throwable ignored) {
        }

        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                submitRefresh();
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        try {
            ctx.registerReceiver(receiver, f);
        } catch (Throwable ignored) {
        }

        if (bt != null) {
            try {
                bt.getProfileProxy(ctx, new BluetoothProfile.ServiceListener() {
                    @Override
                    public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        a2dp = (BluetoothA2dp) proxy;
                        submitRefresh();
                    }

                    @Override
                    public void onServiceDisconnected(int profile) {
                        a2dp = null;
                    }
                }, BluetoothProfile.A2DP);
            } catch (Throwable ignored) {
            }
        }

        submitRefresh();
        main.postDelayed(poll, 3000);
    }

    /** Run refresh() off the main thread. */
    private void submitRefresh() {
        bg.execute(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        });
    }

    public void refresh() {
        DataHub.Conn c = hub.conn;
        // v3.5.4: log connectivity transitions (one of the handover backlog
        // items) - a state flip here explains "蓝牙歌词断了/热点自己关了".
        boolean oldWifi = c.wifi, oldHs = c.hotspot, oldBt = c.bluetooth;
        boolean oldPhone = c.phoneConnected;
        synchronized (c) {
            if (wifi != null) {
                try {
                    c.wifi = wifi.isWifiEnabled();
                } catch (Throwable ignored) {
                }
                c.hotspot = readApEnabled();
            }
            if (bt != null) {
                try {
                    c.bluetooth = bt.isEnabled();
                } catch (Throwable t) {
                    // v3.5.6: no longer silent - the 20260917 U-disk log showed
                    // bluetooth stuck false while BT music streamed, and a
                    // swallowed exception here is the prime suspect.
                    android.util.Log.w("Conn", "bt.isEnabled: " + t);
                }
            }
            // v3.5.6: BT music as live proof. On this head unit isEnabled()
            // can report false while AVRCP metadata keeps arriving, so treat
            // fresh track metadata as bluetooth-on for the status strip.
            if (!c.bluetooth) {
                synchronized (hub.music) {
                    c.bluetooth = hub.music.lastMetaAt > 0
                            && SystemClock.elapsedRealtime() - hub.music.lastMetaAt < 30000;
                }
            }
            readPhone();
        }
        if (oldWifi != c.wifi || oldHs != c.hotspot
                || oldBt != c.bluetooth || oldPhone != c.phoneConnected) {
            hub.logPublic("CONN", "状态变化 WiFi=" + c.wifi
                    + "(原" + oldWifi + ") 热点=" + c.hotspot + "(原" + oldHs
                    + ") 蓝牙=" + c.bluetooth + "(原" + oldBt
                    + ") 手机=" + c.phoneConnected + "(原" + oldPhone
                    + (c.phoneConnected ? " " + c.phoneName : "") + ")");
        }
        hub.notifyConn();
    }

    private boolean readApEnabled() {
        try {
            Method m = WifiManager.class.getMethod("isWifiApEnabled");
            return (Boolean) m.invoke(wifi);
        } catch (Throwable t) {
            return false;
        }
    }

    private void readPhone() {
        DataHub.Conn c = hub.conn;
        if (a2dp == null) return;
        try {
            List<BluetoothDevice> ds = a2dp.getConnectedDevices();
            if (ds != null && !ds.isEmpty()) {
                BluetoothDevice d = ds.get(0);
                String name = d.getName();
                c.phoneName = name != null ? name : "已连接设备";
                c.phoneConnected = true;
            } else {
                c.phoneConnected = false;
                c.phoneName = "";
            }
        } catch (Throwable ignored) {
        }
    }

    /** @return true when the toggle actually went through. */
    public boolean setWifi(boolean on) {
        try {
            boolean ok = wifi.setWifiEnabled(on);
            submitRefresh();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    /** @return true when the system accepted the hotspot toggle. */
    public boolean setHotspot(boolean on) {
        try {
            Method m = WifiManager.class.getMethod("setWifiApEnabled",
                    Class.forName("android.net.wifi.WifiConfiguration"), boolean.class);
            boolean ok = (Boolean) m.invoke(wifi, null, on);
            submitRefresh();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    /** @return true when bluetooth enable/disable was accepted. */
    public boolean setBluetooth(boolean on) {
        if (bt == null) return false;
        boolean ok = on ? bt.enable() : bt.disable();
        submitRefresh();
        return ok;
    }

    public void stop() {
        main.removeCallbacks(poll);
        if (receiver != null && ctx != null) {
            try {
                ctx.unregisterReceiver(receiver);
            } catch (Throwable ignored) {
            }
        }
    }
}
