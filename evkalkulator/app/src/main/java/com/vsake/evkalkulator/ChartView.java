package com.vsake.evkalkulator;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Wykres prędkości (km/h) od czasu (s). */
public class ChartView extends View {
    private float[] t, v;
    private float vTop;
    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(Paint.ANTI_ALIAS_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG),
            dash = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public ChartView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        axis.setColor(0xFF8A94A6); axis.setStrokeWidth(1.2f * d);
        grid.setColor(0xFF2A3140); grid.setStrokeWidth(1 * d);
        line.setColor(0xFFFFB020); line.setStrokeWidth(2.6f * d); line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        fill.setColor(0x33FFB020); fill.setStyle(Paint.Style.FILL);
        text.setColor(0xFFB8C0CC); text.setTextSize(11 * d);
        dash.setColor(0xFF4FC3F7); dash.setStrokeWidth(1.4f * d); dash.setStyle(Paint.Style.STROKE);
        dash.setPathEffect(new DashPathEffect(new float[]{6 * d, 5 * d}, 0));
    }

    public void setData(float[] t, float[] v, float vTop) {
        this.t = t; this.v = v; this.vTop = vTop;
        invalidate();
    }

    static float niceStep(float range, int target) {
        float raw = range / target;
        float mag = (float) Math.pow(10, Math.floor(Math.log10(raw)));
        float n = raw / mag;
        float s = n < 1.5f ? 1 : n < 3 ? 2 : n < 7 ? 5 : 10;
        return s * mag;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (t == null || t.length < 2) return;
        float w = getWidth(), h = getHeight();
        float L = 38 * d, R = 12 * d, T = 14 * d, B = 28 * d;
        float tMax = t[t.length - 1];
        float vMax = Math.max(vTop, v[v.length - 1]) * 1.1f;
        if (tMax <= 0 || vMax <= 0) return;
        float sx = (w - L - R) / tMax, sy = (h - T - B) / vMax;

        float vs = niceStep(vMax, 5);
        text.setTextAlign(Paint.Align.RIGHT);
        for (float y = 0; y <= vMax; y += vs) {
            float py = h - B - y * sy;
            c.drawLine(L, py, w - R, py, grid);
            c.drawText(fmt(y), L - 5 * d, py + 4 * d, text);
        }
        float ts = niceStep(tMax, 5);
        text.setTextAlign(Paint.Align.CENTER);
        for (float x = 0; x <= tMax + 1e-4; x += ts) {
            float px = L + x * sx;
            c.drawLine(px, T, px, h - B, grid);
            c.drawText(fmt(x) + " s", px, h - B + 16 * d, text);
        }
        c.drawLine(L, h - B, w - R, h - B, axis);
        c.drawLine(L, T, L, h - B, axis);

        float py = h - B - vTop * sy;
        c.drawLine(L, py, w - R, py, dash);
        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(0xFF4FC3F7);
        c.drawText("max " + Math.round(vTop) + " km/h", w - R - 2 * d, py - 5 * d, text);
        text.setColor(0xFFB8C0CC);

        Path p = new Path(), f = new Path();
        f.moveTo(L, h - B);
        for (int i = 0; i < t.length; i++) {
            float x = L + t[i] * sx, y = h - B - v[i] * sy;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            f.lineTo(x, y);
        }
        f.lineTo(L + t[t.length - 1] * sx, h - B);
        f.close();
        c.drawPath(f, fill);
        c.drawPath(p, line);
    }

    private static String fmt(float x) {
        if (Math.abs(x - Math.round(x)) < 1e-3) return String.valueOf(Math.round(x));
        return String.format(java.util.Locale.US, "%.1f", x).replace('.', ',');
    }
}
