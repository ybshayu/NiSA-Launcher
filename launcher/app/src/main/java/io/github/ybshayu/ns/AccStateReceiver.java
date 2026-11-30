package io.github.ybshayu.ns;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import io.github.ybshayu.ns.diag.FlightLog;

/**
 * Receives HSAE ACC state broadcast.
 *
 * Per protocol manual section 6:
 * - Action: com.hsae.auto.ACTION_ACC_STATE
 * - ACC ON = ignition on (car electronics active)
 * - ACC OFF = ignition off (car electronics shutting down)
 *
 * The launcher uses this to:
 * - Update the ACC pill in status bar
 * - Pause/resume car data polling
 * - Future: manage wake-up recording window
 */
public class AccStateReceiver extends BroadcastReceiver {

    private static final String TAG = "AccStateReceiver";
    private static final String ACTION = "com.hsae.auto.ACTION_ACC_STATE";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;

        String action = intent.getAction();
        if (!ACTION.equals(action)) return;

        boolean accOn = intent.getBooleanExtra("acc_state", false);
        // Some systems use int
        if (!accOn) {
            int state = intent.getIntExtra("acc_state", -1);
            if (state == 1) accOn = true;
        }

        Log.i(TAG, "ACC state: " + (accOn ? "ON" : "OFF"));
        // v3.3.2: ACC OFF means power is about to be cut - flush synchronously
        // so the last lines do not die with the process.
        try {
            FlightLog fl = FlightLog.get(context);
            if (accOn) fl.log("ACC", "ACC ON 点火");
            else fl.logSync("ACC", "ACC OFF 熄火");
        } catch (Throwable ignored) {
        }
        // M2: DataHub will subscribe to ACC state to pause/resume car data polling.
    }
}
