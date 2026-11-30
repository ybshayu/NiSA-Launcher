package io.github.ybshayu.ns.data;

import android.content.Context;
import android.os.Handler;

import io.github.ybshayu.ns.binder.AirClient;

/**
 * Air conditioner bridge over IBINDER_AIR (no key required, verified 0910:
 * AIR_MANAGER is missing on this unit - AIR is the live one).
 */
public final class AirProvider {

    private final DataHub hub;
    private final Handler main;
    private AirClient client;
    private boolean registered;

    public static final class AirState {
        public boolean connected, ac, maxAc, auto, dual, internalRecycle;
        public boolean outerCirculation, frontDefrost, rearDefrost, onOff;
        public int leftTemp, rightTemp, windSpeed, mode, panelType;
        public boolean serviceOnline;
        public long updatedMs;
    }

    public final AirState state = new AirState();

    public AirProvider(DataHub hub, Handler main) {
        this.hub = hub;
        this.main = main;
    }

    public void start() {
        main.post(new Runnable() {
            @Override
            public void run() {
                try {
                    client = AirClient.connect();
                } catch (Throwable t) {
                    client = null;
                }
                if (client == null) {
                    state.serviceOnline = false;
                    return;
                }
                state.serviceOnline = true;
                client.setCallback(new AirClient.Callback() {
                    @Override
                    public void onAirData(AirClient.AirData d) {
                        copyFrom(d);
                    }
                });
                registered = client.register();
                refresh();
            }
        });
    }

    public void refresh() {
        if (client == null) return;
        try {
            client.refresh();
            copyFrom(client.getData());
        } catch (Throwable ignored) {
        }
    }

    private void copyFrom(AirClient.AirData d) {
        synchronized (state) {
            state.connected = d.connected;
            state.ac = d.ac;
            state.maxAc = d.maxAc;
            state.auto = d.auto;
            state.dual = d.dual;
            state.internalRecycle = d.internalRecycle;
            state.outerCirculation = d.outerCirculation;
            state.frontDefrost = d.frontDefrost;
            state.rearDefrost = d.rearDefrost;
            state.onOff = d.onOff;
            state.leftTemp = d.leftTemp;
            state.rightTemp = d.rightTemp;
            state.windSpeed = d.windSpeed;
            state.mode = d.mode;
            state.panelType = d.panelType;
            state.updatedMs = android.os.SystemClock.elapsedRealtime();
        }
        hub.notifyAirPublic();
    }

    // ---- write side ----

    public void setAc(boolean on) {
        if (client != null) client.setAc(on);
    }

    public void setInternalRecycle(boolean on) {
        if (client != null) client.setInternalRecycle(on);
    }

    public void setRearDefrost(boolean on) {
        if (client != null) client.setRearDefrost(on);
    }

    public void setMode(int mode) {
        if (client != null) client.setMode(mode);
    }

    public void setDual(boolean on) {
        if (client != null) client.setDual(on);
    }

    /** HSAE temps run in tenths of a degree (240 = 24.0C, 165-320). */
    public void setTemp(boolean left, int tenthDegree) {
        int v = Math.max(165, Math.min(320, tenthDegree));
        if (client != null) {
            if (left) client.setLeftTemperature(v);
            else client.setRightTemperature(v);
        }
    }

    public void stepTemp(boolean left, boolean up) {
        if (client != null) client.stepTemperature(left ? 0 : 1, up);
        refresh();
    }

    /** v2.1.5：看门狗/自检页用——是否持有连接。 */
    public boolean isBound() {
        return client != null;
    }

    public void stop() {
        // AirClient exposes no unregister transact - dropping the reference is
        // all we can do (the stub is tied to this client instance anyway).
        client = null;
    }

    public static String fmtTemp(int raw) {
        return AirClient.formatTemp(raw);
    }
}
