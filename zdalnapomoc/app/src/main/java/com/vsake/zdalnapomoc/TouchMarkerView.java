package com.vsake.zdalnapomoc;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Pełnoekranowa, NIEPRZECHWYTUJĄCA nakładka rysująca znaczniki zdalnych gestów:
 * pulsujące kółko w miejscu dotknięcia, linia przy przewijaniu oraz podpis
 * „co kliknięto". Dzięki temu właściciel na bieżąco widzi, gdzie i w co klika
 * zdalny pomocnik.
 */
public class TouchMarkerView extends View {

    private static final long TAP_MS = 1000;
    private static final long SWIPE_MS = 1200;

    private static class Mark {
        int type;            // 0 = tap, 1 = longpress, 2 = swipe
        float x, y, x2, y2;
        String label;
        long start;
    }

    private final List<Mark> marks = new ArrayList<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public TouchMarkerView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        fill.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3 * d);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(5 * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(Color.parseColor("#E53935"));
        text.setColor(Color.WHITE);
        text.setTextSize(13 * d);
        textBg.setColor(Color.parseColor("#D0111827"));
        textBg.setStyle(Paint.Style.FILL);
    }

    public void addTap(float x, float y, String label, boolean longPress) {
        Mark m = new Mark();
        m.type = longPress ? 1 : 0;
        m.x = x; m.y = y; m.label = label; m.start = SystemClock.uptimeMillis();
        synchronized (marks) { marks.add(m); }
        postInvalidateOnAnimation();
    }

    public void addSwipe(float x1, float y1, float x2, float y2) {
        Mark m = new Mark();
        m.type = 2;
        m.x = x1; m.y = y1; m.x2 = x2; m.y2 = y2; m.start = SystemClock.uptimeMillis();
        synchronized (marks) { marks.add(m); }
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        boolean alive = false;

        synchronized (marks) {
            Iterator<Mark> it = marks.iterator();
            while (it.hasNext()) {
                Mark m = it.next();
                long life = (m.type == 2) ? SWIPE_MS : TAP_MS;
                float t = (now - m.start) / (float) life;   // 0..1
                if (t >= 1f) { it.remove(); continue; }
                alive = true;
                int alpha = (int) (255 * (1f - t));

                if (m.type == 2) {
                    line.setAlpha(alpha);
                    canvas.drawLine(m.x, m.y, m.x2, m.y2, line);
                    // punkt sunący wzdłuż gestu
                    float px = m.x + (m.x2 - m.x) * Math.min(1f, t * 1.3f);
                    float py = m.y + (m.y2 - m.y) * Math.min(1f, t * 1.3f);
                    fill.setColor(Color.parseColor("#E53935")); fill.setAlpha(alpha);
                    canvas.drawCircle(px, py, 10 * d, fill);
                    drawDot(canvas, m.x, m.y, alpha);
                    drawDot(canvas, m.x2, m.y2, alpha);
                } else {
                    float base = (m.type == 1) ? 16 * d : 12 * d;
                    float grow = (m.type == 1) ? 56 * d : 46 * d;
                    float r = base + grow * t;
                    ring.setColor(Color.parseColor("#E53935")); ring.setAlpha(alpha);
                    canvas.drawCircle(m.x, m.y, r, ring);
                    fill.setColor(Color.parseColor("#66E53935")); fill.setAlpha((int) (120 * (1f - t)));
                    canvas.drawCircle(m.x, m.y, base, fill);
                    fill.setColor(Color.parseColor("#E53935")); fill.setAlpha(alpha);
                    canvas.drawCircle(m.x, m.y, 5 * d, fill);
                    if (m.label != null && !m.label.isEmpty() && t < 0.85f) {
                        drawLabel(canvas, m.x, m.y - base - 10 * d, m.label, alpha);
                    }
                }
            }
        }
        if (alive) postInvalidateOnAnimation();
    }

    private void drawDot(Canvas c, float x, float y, int alpha) {
        fill.setColor(Color.WHITE); fill.setAlpha(alpha);
        c.drawCircle(x, y, 6 * d, fill);
        fill.setColor(Color.parseColor("#E53935")); fill.setAlpha(alpha);
        c.drawCircle(x, y, 4 * d, fill);
    }

    private void drawLabel(Canvas c, float cx, float cy, String s, int alpha) {
        if (s.length() > 40) s = s.substring(0, 40) + "…";
        float tw = text.measureText(s);
        float pad = 6 * d;
        float left = cx - tw / 2 - pad;
        float right = cx + tw / 2 + pad;
        float top = cy - 15 * d - pad;
        float bottom = cy + pad;
        // utrzymaj w ekranie poziomo
        float w = getWidth();
        if (left < 4 * d) { float dx = 4 * d - left; left += dx; right += dx; cx += dx; }
        if (right > w - 4 * d) { float dx = right - (w - 4 * d); left -= dx; right -= dx; cx -= dx; }
        textBg.setAlpha((int) (0.82f * alpha));
        c.drawRoundRect(new RectF(left, top, right, bottom), 8 * d, 8 * d, textBg);
        text.setAlpha(alpha);
        c.drawText(s, cx - tw / 2, bottom - pad - 2 * d, text);
    }
}
