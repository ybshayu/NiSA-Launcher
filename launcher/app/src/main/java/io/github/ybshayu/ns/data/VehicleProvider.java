package io.github.ybshayu.ns.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import io.github.ybshayu.ns.binder.VehicleClient;

/**
 * Vehicle bus bridge: binder callbacks for realtime values plus a polling
 * fallback for the fields this car delivers as one-shot events (doors, gear,
 * ignition - the 0910 probe saw only CB_SPEED callbacks, everything else
 * needs polling getters).
 */
public final class VehicleProvider {

    private static final long POLL_MS = 2000;

    private final DataHub hub;
    private final Handler main;
    private VehicleClient client;
    private boolean registered;
    private long lastCbMs;
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            pollOnce();
            main.postDelayed(this, POLL_MS);
        }
    };

    public VehicleProvider(DataHub hub, Handler main) {
        this.hub = hub;
        this.main = main;
    }

    public void start() {
        main.post(new Runnable() {
            @Override
            public void run() {
                connect();
            }
        });
    }

    private void connect() {
        try {
            client = VehicleClient.connect();
        } catch (Throwable t) {
            client = null;
        }
        if (client == null) {
            hub.car.serviceOnline = false;
            hub.fl().log("VEH", "VEHICLE binder 不可用");
            return;
        }
        hub.car.serviceOnline = true;
        registered = client.register(hubCtx().getPackageName());
        hub.fl().log("VEH", "VEHICLE 注册=" + registered);
        client.setCallback(new VehicleClient.Callback() {
            @Override
            public void onVehicleData(VehicleClient.VehicleData d) {
                copyFrom(d);
            }
        });
        pollOnce();
        main.postDelayed(poll, POLL_MS);
    }

    private Context hubCtx() {
        return AppCtx.get();
    }

    private int lastLogSpeed = Integer.MIN_VALUE;
    private int lastLogPark = Integer.MIN_VALUE;
    private boolean lastLogAcc;
    private long lastLogMileage = Long.MIN_VALUE;
    private long lastVehLogAt;

    private void copyFrom(VehicleClient.VehicleData d) {
        DataHub.Car c = hub.car;
        synchronized (c) {
            // v3.2.1: value log - proves whether the car delivers
            // totalMileage etc. (B2 arbitration), 30 s heartbeat
            long nowL = android.os.SystemClock.elapsedRealtime();
            boolean vehChanged = d.speed != lastLogSpeed
                    || d.parkState != lastLogPark || d.acc != lastLogAcc
                    || d.totalMileage != lastLogMileage;
            if (vehChanged || nowL - lastVehLogAt > 30000) {
                lastLogSpeed = d.speed;
                lastLogPark = d.parkState;
                lastLogAcc = d.acc;
                lastLogMileage = d.totalMileage;
                lastVehLogAt = nowL;
                hub.fl().log("VEH", "回调 车速=" + d.speed + " 挡位=" + d.gear
                        + " 驻车=" + d.parkState + " ACC=" + d.acc
                        + " 里程=" + d.totalMileage);
            }
            if (d.speed >= 0) {
                c.speed = d.speed;
                lastCbMs = android.os.SystemClock.elapsedRealtime();
            }
            if (d.rpm > 0) c.rpm = d.rpm;
            if (d.fuelPercent > 0) c.fuelPercent = d.fuelPercent;
            if (d.avgFuel > 0) c.avgFuel = d.avgFuel;
            if (d.batteryPercent > 0) c.batteryPercent = d.batteryPercent;
            if (d.parkState >= 0) c.parkState = d.parkState;
            if (d.totalMileage > 0) c.totalMileage = d.totalMileage;
            c.doors = d.doors;
            c.ign = d.ign;
            /* v1.9.15：**不要**用回调里的 d.acc 覆盖 c.acc。
             * 2026-10-16 实车日志：247 条回调全是 ACC=false（车速 30-60 时也是），
             * 而同一时刻诊断帧 acc=1、轮询 isAccOn() 也报 true。两个来源互相覆盖，
             * 导致 ACC 每秒抖动，场景助手把"上车问候"触发了 60 次。
             * ACC 的权威来源改为 DiagnoseProvider（诊断字节）与 pollOnce 的 isAccOn()。 */
            // c.acc = d.acc;   // 已移除：回调的 ACC 字段在本车不可信

            /* 挡位：回调的 d.gear 在本车恒为 0（日志 247/247），但车实际在 D 挡行驶。
             * 没有挡位信号可用，只能按驻车/车速推：P 挡(pkb=1) → P，行驶 → D，
             * 静止且非 P 保持上一次（等红灯时仍是 D）。R/N 无法区分，属已知限制。 */
            if (d.parkState == 1) c.gear = 0;
            else if (d.speed > 0) c.gear = 3;
            else if (d.gear > 0) c.gear = d.gear;
            // ILL lights state (event type - arrives when lights change)
            if (d.illReceived && (d.beamLight != c.beamLight || !c.illKnown)) {
                hub.fl().log("ILL", "灯光状态 大灯=" + d.beamLight
                        + " 远光=" + d.highBeam + " 后灯=" + d.rearLight
                        + " 前雾=" + d.frontFog);
            }
            if (d.illReceived) {
                c.beamLight = d.beamLight;
                c.highBeam = d.highBeam;
                c.rearLight = d.rearLight;
                c.frontFog = d.frontFog;
                c.illKnown = true;
            }
            c.updatedMs = android.os.SystemClock.elapsedRealtime();
        }
        // v3.3.2: ILL lights feed day/night as well (see DataHub.onLightChanged)
        if (d.illReceived) hub.onLightChanged();
        hub.notifyCarPublic();
    }

    private void pollOnce() {
        if (client == null || !registered) return;
        try {
            DataHub.Car c = hub.car;
            synchronized (c) {
                // Speed: trust the CB_SPEED callback stream; the polled
                // getter is a fallback only after it goes silent for 5 s
                // (0911: mixing both made the readout jump around).
                if (android.os.SystemClock.elapsedRealtime() - lastCbMs > 5000) {
                    int sp = client.getSpeed();
                    if (sp >= 0) c.speed = sp;
                }
                boolean[] doors = client.getDoorState();
                if (doors != null && doors.length >= 5) c.doors = doors;
                c.ign = client.getIgnState();
                c.acc = client.isAccOn();
                int ps = client.getParkState();
                if (ps >= 0) c.parkState = ps;
                c.updatedMs = android.os.SystemClock.elapsedRealtime();
            }
            hub.notifyCarPublic();
        } catch (Throwable ignored) {
        }
    }

    /** v2.1.5：看门狗/自检页用——是否持有连接（不判断代理是否还活着）。 */
    public boolean isBound() {
        return client != null;
    }

    public void stop() {
        main.removeCallbacks(poll);
        if (client != null && registered) {
            try {
                client.unregister();
            } catch (Throwable ignored) {
            }
        }
        client = null;
        registered = false;
    }

    /** App context holder, set from DataHub.start() path. */
    public static final class AppCtx {
        private static Context sCtx;

        static Context get() {
            return sCtx;
        }

        public static void set(Context c) {
            sCtx = c.getApplicationContext();
        }
    }
}
