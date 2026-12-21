package com.vsake.evkalkulator;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Przełącznik segmentowy z przesuwanym wskaźnikiem. */
public class SegView extends View {
    interface Listener { void onSelect(int index); }

    private String[] items;
    private int sel;
    private float pos;
    private Listener listener;
    private ValueAnimator anim;
    private final float d;
    private final float heightDp;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), ind = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
            txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public SegView(Context c, String[] items, float heightDp, float textSp) {
        super(c);
        this.items = items;
        this.heightDp = heightDp;
        d = c.getResources().getDisplayMetrics().density;
        bg.setColor(T.BG2);
        ind.setColor(T.ACCENT);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(T.LINE);
        line.setStrokeWidth(Math.max(1, d));
        txt.setTextSize(textSp * getResources().getDisplayMetrics().scaledDensity);
        txt.setTypeface(T.COND_B);
        txt.setTextAlign(Paint.Align.CENTER);
    }

    void setListener(Listener l) { listener = l; }

    int selected() { return sel; }

    void select(int i, boolean animate) {
        i = Math.max(0, Math.min(items.length - 1, i));
        sel = i;
        if (anim != null) anim.cancel();
        if (!animate || !T.ANIMATE) { pos = i; invalidate(); return; }
        anim = ValueAnimator.ofFloat(pos, i);
        anim.setDuration(260);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> { pos = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(heightDp * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = T.R * d, half = line.getStrokeWidth() / 2;
        r.set(half, half, w - half, h - half);
        c.drawRoundRect(r, rad, rad, bg);
        float seg = w / items.length;
        for (int i = 1; i < items.length; i++) c.drawLine(seg * i, 0, seg * i, h, line);
        c.drawRoundRect(r, rad, rad, line);
        float x = seg * pos;
        r.set(x, 0, x + seg, h);
        c.drawRoundRect(r, rad, rad, ind);
        Paint.FontMetrics fm = txt.getFontMetrics();
        float ty = h / 2f - (fm.ascent + fm.descent) / 2f;
        for (int i = 0; i < items.length; i++) {
            float f = Math.max(0, 1 - Math.abs(pos - i));
            txt.setColor(blend(T.SUB, T.ON_ACCENT, f));
            c.drawText(items[i], seg * i + seg / 2f, ty, txt);
        }
    }

    static int blend(int a, int b, float f) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bgc = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | (Math.round(ar + (br - ar) * f) << 16) | (Math.round(ag + (bgc - ag) * f) << 8)
                | Math.round(ab + (bb - ab) * f);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int i = (int) (e.getX() / (getWidth() / (float) items.length));
            i = Math.max(0, Math.min(items.length - 1, i));
            if (i != sel) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                select(i, true);
                if (listener != null) listener.onSelect(i);
            }
            performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
