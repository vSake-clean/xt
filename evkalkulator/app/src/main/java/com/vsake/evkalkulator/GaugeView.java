package com.vsake.evkalkulator;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Prędkościomierz: płaski łuk w kolorze akcentu, podziałka, duża liczba. */
public class GaugeView extends View {
    private static final float START = 135f, SWEEP = 270f;
    private static final float[] NICE = {20, 30, 40, 50, 60, 80, 100, 120, 150, 200, 250, 300, 400};

    private float value, max = 60, marker = -1;   // wyświetlane (animowane)
    private float tValue, tMax = 60, tMarker = -1; // docelowe
    private boolean empty = true;
    private String label = "PRĘDKOŚĆ MAKS.";
    private ValueAnimator anim;

    private final Paint track, arc, tick, tickMajor, num, big, unit, small, needle, markerP;
    private final RectF oval = new RectF();
    private final float d;

    public GaugeView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        track = stroke(T.TRACK, 10);
        arc = stroke(T.ACCENT, 10);
        tick = stroke(T.LINE, 1.5f);
        tickMajor = stroke(0xFF555A62, 2f);
        needle = stroke(T.TXT, 3f);
        markerP = stroke(T.SUB, 2f);
        num = text(12, T.FAINT, T.COND);
        big = text(84, T.TXT, T.COND_B);
        unit = text(16, T.SUB, T.COND);
        small = text(12, T.SUB, T.COND_B);
        small.setLetterSpacing(0.14f);
    }

    private Paint stroke(int color, float wDp) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeWidth(wDp * d);
        p.setColor(color);
        return p;
    }

    private Paint text(float sp, int color, Typeface tf) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(sp * getResources().getDisplayMetrics().scaledDensity);
        p.setColor(color);
        p.setTypeface(tf);
        p.setTextAlign(Paint.Align.CENTER);
        return p;
    }

    /** km/h; markerKmh = druga prędkość (koło w powietrzu), -1 = brak. */
    public void set(double kmh, double markerKmh, String label) {
        empty = false;
        this.label = label;
        float top = (float) Math.max(kmh, markerKmh) * 1.12f;
        float m = NICE[NICE.length - 1];
        for (float n : NICE) if (n >= top) { m = n; break; }
        animateTo((float) kmh, m, (float) markerKmh);
    }

    public void setEmpty(String label) {
        empty = true;
        this.label = label;
        animateTo(0, tMax, -1);
    }

    private void animateTo(float v, float m, float mk) {
        final float v0 = value, m0 = max, mk0 = marker < 0 ? mk : marker;
        tValue = v; tMax = m; tMarker = mk;
        if (anim != null) anim.cancel();
        if (!T.ANIMATE) { value = v; max = m; marker = mk; invalidate(); return; }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(700);
        anim.setInterpolator(new DecelerateInterpolator(2f));
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            value = v0 + (tValue - v0) * f;
            max = m0 + (tMax - m0) * f;
            marker = tMarker < 0 ? -1 : mk0 + (tMarker - mk0) * f;
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, Math.round(Math.min(w * 0.82f, 320 * d)));
    }

    private float angleOf(float v) { return START + SWEEP * Math.max(0, Math.min(1, v / max)); }

    private void radial(Canvas c, float cx, float cy, double a, float r1, float r2, Paint p) {
        c.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float r = Math.min(w * 0.40f, h * 0.48f);
        float cx = w / 2f, cy = h * 0.53f;
        oval.set(cx - r, cy - r, cx + r, cy + r);

        c.drawArc(oval, START, SWEEP, false, track);
        if (!empty && value > 0.05f) c.drawArc(oval, START, SWEEP * Math.min(1, value / max), false, arc);

        // podziałka
        float step = max <= 30 ? 5 : max <= 60 ? 10 : max <= 150 ? 20 : 50;
        for (float v = 0; v <= max + 0.01f; v += step / 2f) {
            boolean major = Math.abs(v / step - Math.round(v / step)) < 1e-3;
            double a = Math.toRadians(angleOf(v));
            radial(c, cx, cy, a, r - 12 * d, r - (major ? 22 : 17) * d, major ? tickMajor : tick);
            if (major) {
                float rl = r - 36 * d;
                c.drawText(String.valueOf(Math.round(v)), cx + (float) Math.cos(a) * rl,
                        cy + (float) Math.sin(a) * rl + 4 * d, num);
            }
        }

        // prędkość koła w powietrzu: cienka kreska w poprzek łuku
        if (!empty && marker > 0 && marker <= max) radial(c, cx, cy, Math.toRadians(angleOf(marker)), r - 9 * d, r + 9 * d, markerP);
        // koniec wartości: jasna kreska
        if (!empty && value > 0.05f) radial(c, cx, cy, Math.toRadians(angleOf(value)), r - 10 * d, r + 10 * d, needle);

        c.drawText(label, cx, cy - 46 * d, small);
        if (!empty) c.drawText(String.valueOf(Math.round(value)), cx, cy + 26 * d, big);
        c.drawText("km/h", cx, cy + 50 * d, unit);
    }
}
