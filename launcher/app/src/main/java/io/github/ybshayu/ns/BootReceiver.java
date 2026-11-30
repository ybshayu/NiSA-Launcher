package io.github.ybshayu.ns;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import io.github.ybshayu.ns.diag.FlightLog;

/**
 * Receives BOOT_COMPLETED and starts the launcher.
 *
 * Since HomeActivity is a HOME launcher (category HOME in intent-filter),
 * the system will automatically start it on boot after the home intent
 * is sent. This receiver is a backup for non-standard boot flows.
 *
 * Also handles ACC state changes for wake-up recording in the future.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;

        String action = intent.getAction();
        Log.i(TAG, "Received: " + action);

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            // v3.3.2: in the flight log too - the car has no adb, and without
            // this there was no way to tell whether the launcher was restarted.
            try {
                FlightLog.get(context).logSync("BOOT", "开机自启 BOOT_COMPLETED");
            } catch (Throwable ignored) {
            }
            // The launcher will be auto-started by the system as HOME.
            // This is just a log point; if for some reason it doesn't start,
            // we can explicitly launch it here.
            try {
                Intent homeIntent = new Intent(context, HomeActivity.class);
                homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                /* v2.1.0：标记来自开机，HomeActivity 会在 8/20/35 秒后再把桌面拉到前台，
                 * 对付车机自己的高德开机自启动（实车 2026-10-20 反馈）。 */
                homeIntent.putExtra("fromBoot", true);
                context.startActivity(homeIntent);
            } catch (Exception e) {
                Log.w(TAG, "Failed to start launcher: " + e.getMessage());
            }
        }
    }
}
