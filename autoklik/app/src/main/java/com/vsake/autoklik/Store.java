package com.vsake.autoklik;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Zapis nagrań w SharedPreferences jako JSON. */
public class Store {

    /** Jeden ruch palca: od dotknięcia do puszczenia. */
    public static class Move {
        public long delay;          // ms przerwy przed tym ruchem
        public float[] xs, ys;      // punkty na ekranie
        public long[] ts;           // czas punktu od początku ruchu (ms)

        public long duration() { return Math.max(1, ts[ts.length - 1]); }

        public boolean isTap() {
            float dx = xs[xs.length - 1] - xs[0], dy = ys[ys.length - 1] - ys[0];
            return dx * dx + dy * dy < 30 * 30;
        }

        public String describe() {
            String where = "(" + (int) xs[0] + ", " + (int) ys[0] + ")";
            if (isTap()) {
                return (duration() > 500 ? "Przytrzymanie " + where + " " + duration() + " ms" : "Klik " + where);
            }
            return "Przewinięcie " + where + " → (" + (int) xs[xs.length - 1] + ", " + (int) ys[ys.length - 1] + "), " + duration() + " ms";
        }
    }

    public static class Recording {
        public String name;
        public List<Move> moves = new ArrayList<>();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("autoklik", Context.MODE_PRIVATE);
    }

    public static List<Recording> load(Context c) {
        List<Recording> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("recordings", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Recording r = new Recording();
                r.name = o.getString("name");
                JSONArray ms = o.getJSONArray("moves");
                for (int j = 0; j < ms.length(); j++) {
                    JSONObject m = ms.getJSONObject(j);
                    JSONArray p = m.getJSONArray("p");
                    Move mv = new Move();
                    mv.delay = m.getLong("d");
                    int n = p.length() / 3;
                    mv.xs = new float[n]; mv.ys = new float[n]; mv.ts = new long[n];
                    for (int k = 0; k < n; k++) {
                        mv.xs[k] = (float) p.getDouble(k * 3);
                        mv.ys[k] = (float) p.getDouble(k * 3 + 1);
                        mv.ts[k] = p.getLong(k * 3 + 2);
                    }
                    r.moves.add(mv);
                }
                out.add(r);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void saveAll(Context c, List<Recording> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Recording r : list) {
                JSONObject o = new JSONObject();
                o.put("name", r.name);
                JSONArray ms = new JSONArray();
                for (Move mv : r.moves) {
                    JSONObject m = new JSONObject();
                    m.put("d", mv.delay);
                    JSONArray p = new JSONArray();
                    for (int k = 0; k < mv.xs.length; k++) {
                        p.put(Math.round(mv.xs[k])); p.put(Math.round(mv.ys[k])); p.put(mv.ts[k]);
                    }
                    m.put("p", p);
                    ms.put(m);
                }
                o.put("moves", ms);
                arr.put(o);
            }
            prefs(c).edit().putString("recordings", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static void add(Context c, Recording r) {
        List<Recording> list = load(c);
        list.add(r);
        saveAll(c, list);
        setSelected(c, list.size() - 1);
    }

    public static int getSelected(Context c) { return prefs(c).getInt("selected", -1); }
    public static void setSelected(Context c, int i) { prefs(c).edit().putInt("selected", i).apply(); }

    /** Ile razy powtórzyć (0 = bez końca). */
    public static int getRepeats(Context c) { return prefs(c).getInt("repeats", 0); }
    public static void setRepeats(Context c, int n) { prefs(c).edit().putInt("repeats", n).apply(); }

    /** Przerwa między kolejnymi powtórzeniami (ms). */
    public static long getPause(Context c) { return prefs(c).getLong("pause", 1000); }
    public static void setPause(Context c, long ms) { prefs(c).edit().putLong("pause", ms).apply(); }
}
