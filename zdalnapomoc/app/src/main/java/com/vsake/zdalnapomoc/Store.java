package com.vsake.zdalnapomoc;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;

/** Przechowuje bazowy temat sesji i token (wymagany w poleceniach). */
public class Store {
    private final SharedPreferences sp;

    public Store(Context c) {
        sp = c.getSharedPreferences("zdalna", Context.MODE_PRIVATE);
    }

    public String base() { return sp.getString("base", ""); }
    public String token() { return sp.getString("token", ""); }

    public void save(String base, String token) {
        sp.edit().putString("base", base).putString("token", token).apply();
    }

    /** Tworzy nowy, losowy kod sesji (bazę tematu + token). */
    public void regenerate() {
        String rnd = rand(10);
        save("zp-" + rnd, rand(8));
    }

    public void ensure() {
        if (base().isEmpty() || token().isEmpty()) regenerate();
    }

    private static String rand(int n) {
        final String a = "abcdefghijkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(a.charAt(r.nextInt(a.length())));
        return sb.toString();
    }
}
