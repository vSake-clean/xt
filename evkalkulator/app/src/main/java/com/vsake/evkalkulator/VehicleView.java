package com.vsake.evkalkulator;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Schemat pojazdu z boku: dotknięcie koła dodaje lub zdejmuje z niego silnik. */
public class VehicleView extends View {
    interface Listener { void onMotors(int motors); }

    private int vehicle = Icons.SCOOTER, motors = Physics.REAR;
    private boolean air;
    private Listener listener;
    private float spin;
    private long lastFrame;

    private final Paint body = stroke(0xFFB9B6AF), tire = stroke(0xFF6E727A), tireOn = stroke(T.ACCENT),
            hub = fill(T.ACCENT), hubOff = fill(0xFF6E727A), ground = stroke(T.LINE), stand = stroke(0xFF4A4E56),
            spoke = stroke(0xFF50545C), spokeOn = stroke(T.ACCENT), label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private float scale, ox, oy;

    public VehicleView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        label.setTextSize(11 * d);
        label.setTypeface(T.COND_B);
        label.setLetterSpacing(0.12f);
        label.setTextAlign(Paint.Align.CENTER);
        ground.setPathEffect(new DashPathEffect(new float[]{4 * d, 4 * d}, 0));
    }

    private static Paint stroke(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.SQUARE);
        p.setStrokeJoin(Paint.Join.MITER);
        p.setColor(color);
        return p;
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    void setListener(Listener l) { listener = l; }

    void set(int vehicle, int motors, boolean air) {
        this.vehicle = vehicle; this.motors = motors; this.air = air;
        invalidate();
    }

    private boolean driven(int wheel) { // 0 = tył, 1 = przód
        return motors == Physics.DUAL || (wheel == 0 ? motors == Physics.REAR : motors == Physics.FRONT);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), Math.round(170 * d));
    }

    private void layoutScale() {
        float labelSpace = 30 * d, top = 8 * d;
        scale = Math.min((getWidth() - 40 * d) / 21f, (getHeight() - labelSpace - top) / 19f);
        ox = getWidth() / 2f - 12f * scale;
        oy = top - 2.6f * scale;
    }

    @Override
    protected void onDraw(Canvas c) {
        layoutScale();
        Icons.Vehicle v = Icons.get(vehicle);
        float lift = air ? 1.6f * scale : 0;
        float groundY = 0;
        for (float[] w : v.wheels) groundY = Math.max(groundY, oy + (w[1] + w[2]) * scale);
        groundY += 1.5f * d;

        ground.setStrokeWidth(1 * d);
        c.drawLine(0, groundY, getWidth(), groundY, ground);

        if (air) { // podstawka
            stand.setStrokeWidth(2.5f * d);
            float midX = ox + 12f * scale, deckY = groundY - lift - 3.6f * scale;
            c.drawLine(midX - 2.5f * scale, groundY, midX - 1f * scale, deckY, stand);
            c.drawLine(midX + 2.5f * scale, groundY, midX + 1f * scale, deckY, stand);
        }

        c.save();
        c.translate(0, -lift);
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(ox, oy);
        Path p = new Path();
        v.body.transform(m, p);
        body.setStrokeWidth(2.2f * d);
        c.drawPath(p, body);

        for (int i = 0; i < 2; i++) {
            float[] w = v.wheels[i];
            float cx = ox + w[0] * scale, cy = oy + w[1] * scale, r = w[2] * scale;
            boolean on = driven(i);
            Paint t = on ? tireOn : tire;
            t.setStrokeWidth(Math.max(3 * d, r * 0.15f));
            c.drawCircle(cx, cy, r, t);
            Paint sp = on ? spokeOn : spoke;
            sp.setStrokeWidth(1.2f * d);
            float a0 = on ? spin : 0;
            for (int k = 0; k < 6; k++) {
                double a = a0 + Math.PI / 3 * k;
                c.drawLine(cx + (float) Math.cos(a) * r * 0.30f, cy + (float) Math.sin(a) * r * 0.30f,
                        cx + (float) Math.cos(a) * r * 0.80f, cy + (float) Math.sin(a) * r * 0.80f, sp);
            }
            // piasta: silnik = duża pełna piasta w kolorze akcentu
            c.drawCircle(cx, cy, on ? r * 0.30f : 2.5f * d, on ? hub : hubOff);
        }
        c.restore();

        for (int i = 0; i < 2; i++) {
            float cx = ox + v.wheels[i][0] * scale;
            boolean on = driven(i);
            label.setColor(on ? T.ACCENT : T.FAINT);
            c.drawText((i == 0 ? "TYŁ" : "PRZÓD") + (on ? " · SILNIK" : ""), cx, groundY + 19 * d, label);
        }

        if (T.ANIMATE && isShown()) {
            long now = SystemClock.uptimeMillis();
            float dt = lastFrame == 0 ? 0 : Math.min(0.05f, (now - lastFrame) / 1000f);
            lastFrame = now;
            spin += dt * (air ? 9f : 2.2f);
            postInvalidateOnAnimation();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return super.onTouchEvent(e);
        layoutScale();
        Icons.Vehicle v = Icons.get(vehicle);
        int hit = -1;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < 2; i++) {
            float dist = (float) Math.hypot(e.getX() - (ox + v.wheels[i][0] * scale), e.getY() - (oy + v.wheels[i][1] * scale));
            if (dist < best) { best = dist; hit = i; }
        }
        if (best > 70 * d) hit = e.getX() < getWidth() / 2f ? 0 : 1;
        boolean rear = driven(0), front = driven(1);
        if (hit == 0) rear = !rear; else front = !front;
        if (!rear && !front) { if (hit == 0) rear = true; else front = true; }
        int nm = rear && front ? Physics.DUAL : rear ? Physics.REAR : Physics.FRONT;
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (nm != motors) {
            motors = nm;
            invalidate();
            if (listener != null) listener.onMotors(nm);
        }
        performClick();
        return true;
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
