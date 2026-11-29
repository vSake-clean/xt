package com.xt.wiadomosci;

import android.app.Notification;
import android.app.Person;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Czyta powiadomienia z wybranych komunikatorów i wysyła je na zegarek.
 * Rozmowy (MessagingStyle) dają ostatnią wiadomość i nadawcę; w grupach
 * tytuł to "Grupa: Nadawca".
 */
public class NotifService extends NotificationListenerService {
    private static final String TAG = "Wiadomosci";
    private final Dedupe dedupe = new Dedupe(120_000, 80);

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            handle(sbn);
        } catch (Throwable t) {
            Log.w(TAG, "błąd powiadomienia", t);
        }
    }

    @Override
    public void onListenerConnected() {
        new Prefs(this).setListener("działa od " + hhmm(System.currentTimeMillis()));
    }

    @Override
    public void onListenerDisconnected() {
        new Prefs(this).setListener("rozłączony o " + hhmm(System.currentTimeMillis()));
        // poproś system o ponowne podłączenie
        try {
            requestRebind(new android.content.ComponentName(this, NotifService.class));
        } catch (Throwable ignored) {
        }
    }

    private void handle(StatusBarNotification sbn) {
        Prefs prefs = new Prefs(this);
        String pkg = sbn.getPackageName();
        if (getPackageName().equals(pkg)) return;
        String app = label(pkg);
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        if (!prefs.enabled()) { prefs.log(app, "pominięto: wysyłanie wyłączone"); return; }
        if (!prefs.allowed(pkg)) {
            // nie zaśmiecaj dziennika systemowymi powiadomieniami, tylko komunikatorami
            if (Prefs.KNOWN.containsKey(pkg)) prefs.log(app, "pominięto: aplikacja odznaczona");
            return;
        }
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) { prefs.log(app, "pominięto: stałe powiadomienie"); return; }
        Bundle ex = n.extras;
        boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        // podsumowanie grupy ("3 nowe wiadomości") pomijamy, chyba że zawiera rozmowę
        if (summary && ex.getParcelableArray(Notification.EXTRA_MESSAGES) == null) {
            prefs.log(app, "pominięto: podsumowanie grupy");
            return;
        }

        String title = str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (text.isEmpty()) text = str(ex.getCharSequence(Notification.EXTRA_TEXT));
        long time = 0;

        // rozmowa: ostatnia wiadomość i jej nadawca
        Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
            Bundle last = (Bundle) msgs[msgs.length - 1];
            String body = str(last.getCharSequence("text"));
            String sender = str(last.getCharSequence("sender"));
            if (sender.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Object p = last.getParcelable("sender_person");
                if (p instanceof Person && ((Person) p).getName() != null) sender = ((Person) p).getName().toString();
            }
            String convo = str(ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
            if (!body.isEmpty()) {
                text = body;
                if (!convo.isEmpty() && !sender.isEmpty() && !convo.equals(sender)) title = convo + ": " + sender;
                else if (!sender.isEmpty()) title = sender;
                else if (!convo.isEmpty()) title = convo;
                time = last.getLong("time", 0);
            }
        }
        if (text.isEmpty() && title.isEmpty()) { prefs.log(app, "pominięto: puste"); return; }

        long now = System.currentTimeMillis();
        if (!dedupe.fresh(pkg + "|" + title + "|" + text, now)) { prefs.log(app, "pominięto: powtórka"); return; }
        if (prefs.device().isEmpty()) { prefs.log(app, "nie wysłano: nie wybrano zegarka"); return; }
        long ts = time > 0 ? time : sbn.getPostTime();
        String json = Payload.build(Payload.id(pkg, title, text, ts), pkg, app, title, text, ts);
        if (Sender.send(this, prefs.device(), Payload.withPrev(json, prefs.recent()))) {
            prefs.pushRecent(json);
            prefs.setLastSent(hhmm(now) + "  " + app + " – " + title);
            prefs.log(app, "wysłano na zegarek");
        }
    }

    static String hhmm(long t) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(t));
    }

    private String label(String pkg) {
        String known = Prefs.KNOWN.get(pkg);
        if (known != null && !known.startsWith("SMS")) return known;
        if (known != null) return "SMS";
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
