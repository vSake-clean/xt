package com.vsake.evkalkulator;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Suwak z gradientem, krok 1. */
public class SliderView extends View {
    interface Listener { void onValue(float v, boolean fromUser); }

    private final float min, max;
    private float value;
    private Listener listener;
    private boolean dragging;
    private final float d;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
            thumb = new Paint(Paint.ANTI_ALIAS_FLAG),
            tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public SliderView(Context c, float min, float max) {
        super(c);
        this.min = min; this.max = max;
        d = c.getResources().getDisplayMetrics().density;
        track.setColor(T.TRACK);
        fill.setColor(T.ACCENT);
        thumb.setColor(T.TXT);
        tick.setColor(T.LINE);
        tick.setStrokeWidth(Math.max(1, d));
    }

    void setListener(Listener l) { listener = l; }

    float value() { return value; }

    void setValue(float v) { value = Math.max(min, Math.min(max, v)); invalidate(); }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(40 * d));
    }

    private float left() { return 14 * d; }
    private float right() { return getWidth() - 14 * d; }

    @Override
    protected void onDraw(Canvas c) {
        float cy = getHeight() / 2f - 3 * d, h = 4 * d;
        float x = left() + (right() - left()) * (value - min) / (max - min);
        r.set(left(), cy - h / 2, right(), cy + h / 2);
        c.drawRect(r, track);
        for (float v = (float) Math.ceil(min / 10) * 10; v <= max; v += 10) {
            float tx = left() + (right() - left()) * (v - min) / (max - min);
            boolean major = ((int) v) % 50 == 0;
            c.drawLine(tx, cy + 8 * d, tx, cy + (major ? 15 : 11) * d, tick);
        }
        r.set(left(), cy - h / 2, x, cy + h / 2);
        c.drawRect(r, fill);
        r.set(x - (dragging ? 3 : 2) * d, cy - 12 * d, x + (dragging ? 3 : 2) * d, cy + 12 * d);
        c.drawRect(r, thumb);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
            case MotionEvent.ACTION_MOVE: {
                float f = (e.getX() - left()) / (right() - left());
                float v = Math.round(min + Math.max(0, Math.min(1, f)) * (max - min));
                if (v != value) {
                    if (((int) v) % 10 == 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    value = v;
                    if (listener != null) listener.onValue(v, true);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                invalidate();
                performClick();
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
