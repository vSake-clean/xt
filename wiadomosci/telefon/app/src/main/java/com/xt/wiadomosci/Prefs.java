package com.xt.wiadomosci;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Ustawienia: włącznik, adres zegarka, wybrane aplikacje. */
public final class Prefs {
    /** Komunikatory pokazywane na liście (pakiet -> nazwa). */
    public static final Map<String, String> KNOWN = new LinkedHashMap<>();

    static {
        KNOWN.put("com.whatsapp", "WhatsApp");
        KNOWN.put("com.whatsapp.w4b", "WhatsApp Business");
        KNOWN.put("com.facebook.orca", "Messenger");
        KNOWN.put("com.facebook.mlite", "Messenger Lite");
        KNOWN.put("org.telegram.messenger", "Telegram");
        KNOWN.put("com.instagram.android", "Instagram");
        KNOWN.put("com.snapchat.android", "Snapchat");
        KNOWN.put("com.discord", "Discord");
        KNOWN.put("org.thoughtcrime.securesms", "Signal");
        KNOWN.put("com.google.android.apps.messaging", "SMS (Wiadomości Google)");
        KNOWN.put("com.samsung.android.messaging", "SMS (Samsung)");
        KNOWN.put("com.android.mms", "SMS (Xiaomi)");
    }

    /** ile poprzednich wiadomości doklejać */
    static final int RECENT = 2;
    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getSharedPreferences("ustawienia", Context.MODE_PRIVATE);
    }

    public boolean enabled() { return sp.getBoolean("enabled", true); }
    public void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).apply(); }

    public String device() { return sp.getString("device", ""); }
    public void setDevice(String v) { sp.edit().putString("device", v == null ? "" : v.trim().toUpperCase()).apply(); }

    public boolean allApps() { return sp.getBoolean("all", false); }
    public void setAllApps(boolean v) { sp.edit().putBoolean("all", v).apply(); }

    public Set<String> apps() {
        return new HashSet<>(sp.getStringSet("apps", new HashSet<>(KNOWN.keySet())));
    }

    public void setApp(String pkg, boolean on) {
        Set<String> s = apps();
        if (on) s.add(pkg);
        else s.remove(pkg);
        sp.edit().putStringSet("apps", s).apply();
    }

    public boolean allowed(String pkg) {
        if (KNOWN.containsKey(pkg)) return apps().contains(pkg);
        return allApps();
    }

    /** Ostatnio wysłane wiadomości (najnowsza pierwsza), do pola "prev". */
    public java.util.List<String> recent() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < RECENT; i++) {
            String v = sp.getString("recent" + i, "");
            if (!v.isEmpty()) out.add(v);
        }
        return out;
    }

    public void pushRecent(String json) {
        java.util.List<String> r = recent();
        r.add(0, json);
        SharedPreferences.Editor e = sp.edit();
        for (int i = 0; i < RECENT; i++) e.putString("recent" + i, i < r.size() ? r.get(i) : "");
        e.apply();
    }

    public int nextTestNumber() {
        int n = sp.getInt("test", 0) + 1;
        sp.edit().putInt("test", n).apply();
        return n;
    }

    public String lastSent() { return sp.getString("last", ""); }
    public void setLastSent(String v) { sp.edit().putString("last", v).apply(); }

}
