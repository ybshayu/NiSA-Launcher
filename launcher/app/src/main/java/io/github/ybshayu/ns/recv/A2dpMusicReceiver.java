package io.github.ybshayu.ns.recv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import io.github.ybshayu.ns.data.DataHub;

/**
 * Bluetooth music metadata channel (verified 0910: 350 lyric lines over a
 * 30-min drive, no artwork).
 *
 *   action A2DP_METADATA  {Attribute_id, DataType, MetaData}
 *     Attribute_id: 1 = current lyric line, 2 = "artist - title",
 *                   3 = album, 7 = duration ms
 *   action A2DP_PLAYSTATUS {PlayStatus: 1 = playing}
 */
public class A2dpMusicReceiver extends BroadcastReceiver {

    public static final String ACTION_METADATA =
            "android.bluetooth.anw.action.A2DP_METADATA";
    public static final String ACTION_PLAYSTATUS =
            "android.bluetooth.anw.action.A2DP_PLAYSTATUS";

    private final DataHub hub;

    public A2dpMusicReceiver(DataHub hub) {
        this.hub = hub;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (ACTION_METADATA.equals(action)) {
            int attr = intent.getIntExtra("Attribute_id", -1);
            if (attr == 1) {
                String line = intent.getStringExtra("MetaData");
                if (line != null && line.length() > 0) hub.updateLyricLine(line);
            } else if (attr == 2) {
                String s = intent.getStringExtra("MetaData");
                if (s != null && s.length() > 0) hub.updateTrack(s, null, null, 0);
            } else if (attr == 3) {
                String s = intent.getStringExtra("MetaData");
                if (s != null && s.length() > 0) hub.updateTrack(null, null, s, 0);
            } else if (attr == 7) {
                try {
                    String s = intent.getStringExtra("MetaData");
                    if (s != null && s.length() > 0) {
                        hub.updateTrack(null, null, null, Long.parseLong(s.trim()));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        } else if (ACTION_PLAYSTATUS.equals(action)) {
            hub.updatePlayStatus(intent.getIntExtra("PlayStatus", 0) == 1);
        }
    }
}
