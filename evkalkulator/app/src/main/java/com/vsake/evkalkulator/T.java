package com.vsake.evkalkulator;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.TextView;

/**
 * Motyw: grafit + jeden kolor akcentu, płaskie wypełnienia, kwadratowe rogi,
 * cienkie linie zamiast kart. Bez gradientów, cieni i przezroczystości.
 */
final class T {
    private T() {}

    static final int BG = 0xFF121417, BG2 = 0xFF181B1F, LINE = 0xFF2A2E34, TRACK = 0xFF24282E,
            TXT = 0xFFEAE7E1, SUB = 0xFF93969D, FAINT = 0xFF62666E,
            ACCENT = 0xFFF0A23A, ON_ACCENT = 0xFF17120A;

    /** Promień rogów (dp): prawie kwadratowe. */
    static final float R = 2;

    /** Wyłączane w testach zrzutów ekranu, żeby wartości były od razu końcowe. */
    static boolean ANIMATE = true;

    static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface COND = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
    static final Typeface COND_B = Typeface.create("sans-serif-condensed", Typeface.BOLD);

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int alpha(int color, float a) {
        return (Math.round(a * 255) << 24) | (color & 0x00FFFFFF);
    }

    static GradientDrawable box(Context c, int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(R * c.getResources().getDisplayMetrics().density);
        if (stroke != 0) g.setStroke(Math.max(1, dp(c, 1)), stroke);
        return g;
    }

    static Drawable pressable(Context c, Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x1FFFFFFF), content, box(c, Color.WHITE, 0));
    }

    static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Nagłówek sekcji: wersaliki, rozstrzelone. */
    static TextView caps(Context c, String s, int color) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.ROOT), 12.5f, color, COND_B);
        t.setLetterSpacing(0.12f);
        return t;
    }

    /** Liczby: przecinek dziesiętny, twarda spacja co tysiąc (od 10 000). */
    static String num(double v, int dec) {
        String s = String.format(java.util.Locale.US, "%." + dec + "f", v);
        String intPart = s, frac = "";
        int dot = s.indexOf('.');
        if (dot >= 0) { intPart = s.substring(0, dot); frac = "," + s.substring(dot + 1); }
        boolean neg = intPart.startsWith("-");
        if (neg) intPart = intPart.substring(1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < intPart.length(); i++) {
            if (i > 0 && (intPart.length() - i) % 3 == 0 && intPart.length() > 4) b.append('\u00A0');
            b.append(intPart.charAt(i));
        }
        return (neg ? "-" : "") + b + frac;
    }

    /** Liczba bez zbędnych zer po przecinku (np. 27,5 / 48). */
    static String smart(double v) {
        if (Math.abs(v - Math.round(v)) < 1e-9) return num(v, 0);
        String s = num(v, 2);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(",")) s = s.substring(0, s.length() - 1);
        return s;
    }

    static String time(double s) {
        return s < 1 ? num(s, 2) + " s" : s < 20 ? num(s, 1) + " s" : num(s, 0) + " s";
    }
}
