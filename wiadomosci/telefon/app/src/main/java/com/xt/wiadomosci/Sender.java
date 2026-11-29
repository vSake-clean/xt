package com.xt.wiadomosci;

import android.content.Context;
import android.content.Intent;

/**
 * Wysyła tekst do aplikacji "Wiadomości" na zegarku przez Intent API
 * Gadgetbridge (od wersji 2026.11). Gadgetbridge uruchamia aplikację na
 * zegarku i przekazuje jej tekst przez @system.interconnect.
 * W Gadgetbridge trzeba włączyć w ustawieniach zegarka:
 * "Allow messages to watch apps".
 */
public final class Sender {
    public static final String ACTION = "nodomain.freeyourgadget.gadgetbridge.command.SEND_WATCH_APP_MESSAGE";
    /** pakiet aplikacji na zegarku (manifest.json w zegarek/) */
    public static final String WATCH_APP = "com.xt.wiadomosci";

    private Sender() {}

    public static boolean send(Context context, String device, String payload) {
        if (device == null || device.trim().isEmpty()) return false;
        Intent intent = new Intent(ACTION);
        intent.putExtra("device", device.trim().toUpperCase());
        intent.putExtra("appId", WATCH_APP);
        intent.putExtra("payload", payload);
        intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        context.sendBroadcast(intent);
        return true;
    }
}
