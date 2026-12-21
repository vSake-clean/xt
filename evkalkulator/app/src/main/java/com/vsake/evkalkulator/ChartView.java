package com.vsake.evkalkulator;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.List;

/** Wykres prędkości od czasu: animacja rysowania i odczyt palcem. */
public class ChartView extends View {
    private float[] t, v;
    private List<double[]> marks;
    private float vTop, reveal = 1, touchX = -1;
    private ValueAnimator anim;
    private final float d;
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
            fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG),
            top = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
            dotRing = new Paint(Paint.ANTI_ALIAS_FLAG), cross = new Paint(Paint.ANTI_ALIAS_FLAG),
            bubble = new Paint(Paint.ANTI_ALIAS_FLAG), bubbleBorder = new Paint(Paint.ANTI_ALIAS_FLAG),
            bubbleTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rr = new RectF();

    public ChartView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        grid.setColor(T.LINE); grid.setStrokeWidth(1 * d);
        grid.setPathEffect(new DashPathEffect(new float[]{2 * d, 4 * d}, 0));
        line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(2.5f * d); line.setColor(T.ACCENT);
        line.setStrokeJoin(Paint.Join.ROUND);
        fill.setColor(T.alpha(T.ACCENT, 0.08f));
        text.setColor(T.FAINT); text.setTextSize(11 * d); text.setTypeface(T.COND);
        top.setColor(T.SUB); top.setStrokeWidth(1 * d); top.setStyle(Paint.Style.STROKE);
        top.setPathEffect(new DashPathEffect(new float[]{6 * d, 4 * d}, 0));
        dot.setColor(T.TXT);
        dotRing.setColor(T.BG);
        cross.setColor(T.SUB); cross.setStrokeWidth(1 * d);
        bubble.setColor(T.BG2);
        bubbleBorder.setColor(T.LINE); bubbleBorder.setStyle(Paint.Style.STROKE); bubbleBorder.setStrokeWidth(Math.max(1, d));
        bubbleTxt.setColor(T.TXT); bubbleTxt.setTextSize(13 * d); bubbleTxt.setTypeface(T.COND_B);
        bubbleTxt.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(float[] t, float[] v, float vTop, List<double[]> marks) {
        this.t = t; this.v = v; this.vTop = vTop; this.marks = marks;
        if (anim != null) anim.cancel();
        if (!T.ANIMATE) { reveal = 1; invalidate(); return; }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(800);
        anim.setInterpolator(new DecelerateInterpolator(1.5f));
        anim.addUpdateListener(a -> { reveal = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    static float niceStep(float range, int target) {
        float raw = range / target;
        float mag = (float) Math.pow(10, Math.floor(Math.log10(raw)));
        float n = raw / mag;
        float s = n < 1.5f ? 1 : n < 3 ? 2 : n < 7 ? 5 : 10;
        return s * mag;
    }

    private float L, R, Tp, B, sx, sy;

    @Override
    protected void onDraw(Canvas c) {
        if (t == null || t.length < 2) return;
        float w = getWidth(), h = getHeight();
        L = 34 * d; R = 10 * d; Tp = 18 * d; B = 24 * d;
        float tMax = t[t.length - 1];
        float vMax = vTop * 1.18f;
        if (tMax <= 0 || vMax <= 0) return;
        sx = (w - L - R) / tMax; sy = (h - Tp - B) / vMax;

        float vs = niceStep(vMax, 4);
        text.setTextAlign(Paint.Align.RIGHT);
        for (float y = 0; y <= vMax; y += vs) {
            float py = h - B - y * sy;
            c.drawLine(L, py, w - R, py, grid);
            c.drawText(fmt(y), L - 6 * d, py + 4 * d, text);
        }
        float ts = niceStep(tMax, 4);
        text.setTextAlign(Paint.Align.CENTER);
        for (float x = 0; x <= tMax + 1e-4; x += ts) {
            float px = L + x * sx;
            c.drawText(fmt(x) + " s", px, h - 6 * d, text);
        }

        float py = h - B - vTop * sy;
        c.drawLine(L, py, w - R, py, top);

        float tCut = tMax * reveal;
        Path p = new Path(), f = new Path();
        f.moveTo(L, h - B);
        float lastX = L, lastY = h - B;
        for (int i = 0; i < t.length; i++) {
            if (t[i] > tCut) break;
            float x = L + t[i] * sx, y = h - B - v[i] * sy;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            f.lineTo(x, y);
            lastX = x; lastY = y;
        }
        f.lineTo(lastX, h - B);
        f.close();
        c.drawPath(f, fill);
        c.drawPath(p, line);

        // progi (np. 0–25 km/h)
        if (marks != null) for (double[] m : marks) {
            if (m[1] > tCut) continue;
            float x = L + (float) m[1] * sx, y = h - B - (float) m[0] * sy;
            c.drawRect(x - 4.5f * d, y - 4.5f * d, x + 4.5f * d, y + 4.5f * d, dotRing);
            c.drawRect(x - 3f * d, y - 3f * d, x + 3f * d, y + 3f * d, dot);
        }

        // odczyt palcem
        if (touchX >= 0) {
            float tt = Math.max(0, Math.min(tMax, (touchX - L) / sx));
            float vv = interp(tt);
            float x = L + tt * sx, y = h - B - vv * sy;
            c.drawLine(x, Tp - 6 * d, x, h - B, cross);
            c.drawRect(x - 5 * d, y - 5 * d, x + 5 * d, y + 5 * d, dotRing);
            c.drawRect(x - 3.5f * d, y - 3.5f * d, x + 3.5f * d, y + 3.5f * d, fillAccent());
            String s = T.num(tt, tt < 10 ? 1 : 0) + " s  ·  " + Math.round(vv) + " km/h";
            float tw = bubbleTxt.measureText(s) + 20 * d;
            float bx = Math.max(tw / 2, Math.min(w - tw / 2, x));
            float by = Math.max(Tp + 2 * d, y - 34 * d);
            rr.set(bx - tw / 2, by - 14 * d, bx + tw / 2, by + 12 * d);
            c.drawRect(rr, bubble);
            c.drawRect(rr, bubbleBorder);
            c.drawText(s, bx, by + 4 * d, bubbleTxt);
        }
    }

    private Paint accentFill;

    private Paint fillAccent() {
        if (accentFill == null) { accentFill = new Paint(Paint.ANTI_ALIAS_FLAG); accentFill.setColor(T.ACCENT); }
        return accentFill;
    }

    private float interp(float tt) {
        for (int i = 1; i < t.length; i++) {
            if (t[i] >= tt) {
                float f = (tt - t[i - 1]) / Math.max(1e-6f, t[i] - t[i - 1]);
                return v[i - 1] + (v[i] - v[i - 1]) * f;
            }
        }
        return v[v.length - 1];
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
            case MotionEvent.ACTION_MOVE:
                touchX = e.getX();
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchX = -1;
                invalidate();
                performClick();
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }

    private static String fmt(float x) {
        if (Math.abs(x - Math.round(x)) < 1e-3) return String.valueOf(Math.round(x));
        return T.num(x, 1);
    }
}
