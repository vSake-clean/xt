package com.vsake.tiktokneo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Ustawienia aplikacji i budowa skryptu wstrzykiwanego do strony. */
public final class Prefs {
    static final String MENU_LABEL = "TikTok Premium";

    private static final String FILE = "neo";
    private static final String ADS = "block_ads";
    private static final String PROMPTS = "hide_app_prompts";
    private static final String BLOCKED = "blocked_count";
    private static final String RELOAD = "reload_needed";
    private static final String FAB = "show_premium_button";
    private static final String FAB_SIDE = "premium_button_side";
    private static final String FAB_Y = "premium_button_y";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean blockAds(Context c) { return sp(c).getBoolean(ADS, true); }
    static void setBlockAds(Context c, boolean v) { sp(c).edit().putBoolean(ADS, v).apply(); }

    static boolean hidePrompts(Context c) { return sp(c).getBoolean(PROMPTS, true); }
    static void setHidePrompts(Context c, boolean v) { sp(c).edit().putBoolean(PROMPTS, v).apply(); }

    /** Pływający przycisk Premium: widoczność, strona (0 lewa, 1 prawa), wysokość 0..1. */
    static boolean showFab(Context c) { return sp(c).getBoolean(FAB, true); }
    static void setShowFab(Context c, boolean v) { sp(c).edit().putBoolean(FAB, v).apply(); }
    static int fabSide(Context c) { return sp(c).getInt(FAB_SIDE, 0); }
    static float fabY(Context c) { return sp(c).getFloat(FAB_Y, 0.22f); }
    static void setFabPos(Context c, int side, float y) {
        sp(c).edit().putInt(FAB_SIDE, side).putFloat(FAB_Y, y).apply();
    }

    static long blocked(Context c) { return sp(c).getLong(BLOCKED, 0); }
    static void addBlocked(Context c, long n) {
        if (n <= 0) return;
        SharedPreferences p = sp(c);
        p.edit().putLong(BLOCKED, p.getLong(BLOCKED, 0) + n).apply();
    }
    static void resetBlocked(Context c) { sp(c).edit().putLong(BLOCKED, 0).apply(); }

    /** Prośba z ustawień o przeładowanie strony głównej (np. po wylogowaniu). */
    static void requestReload(Context c) { sp(c).edit().putBoolean(RELOAD, true).apply(); }
    static boolean takeReload(Context c) {
        boolean r = sp(c).getBoolean(RELOAD, false);
        if (r) sp(c).edit().putBoolean(RELOAD, false).apply();
        return r;
    }

    /** Skrypt z assets/neo.js z wstawioną bieżącą konfiguracją. */
    static String script(Context c) {
        String tpl;
        try (InputStream in = c.getAssets().open("neo.js")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            tpl = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
        JSONObject cfg = new JSONObject();
        try {
            cfg.put("ads", blockAds(c));
            cfg.put("noAppPrompts", hidePrompts(c));
            cfg.put("menuLabel", MENU_LABEL);
        } catch (Exception ignored) {
            // JSONObject.put rzuca tylko dla NaN/null klucza
        }
        return tpl.replace("__NEO_CFG__", cfg.toString());
    }
}
