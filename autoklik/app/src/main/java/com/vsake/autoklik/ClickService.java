package com.vsake.autoklik;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Usługa dostępności: pływający panel, nagrywanie dotknięć (przezroczysta warstwa,
 * która zapisuje ruch i od razu przekazuje go do aplikacji pod spodem) oraz odtwarzanie w pętli.
 */
public class ClickService extends AccessibilityService {

    public static ClickService instance;

    private enum State { IDLE, RECORDING, PLAYING }
    private State state = State.IDLE;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private LinearLayout panel;
    private WindowManager.LayoutParams panelLp;
    private TextView status;
    private View capture;
    private WindowManager.LayoutParams captureLp;

    // nagrywanie
    private Store.Recording rec;
    private long lastEnd;
    private long downTime;
    private final List<float[]> pts = new ArrayList<>();
    private final List<Long> pTimes = new ArrayList<>();

    // odtwarzanie
    private Store.Recording playing;
    private int playIndex, loopNo, repeats;
    private long pause;

    @Override
    protected void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        showPanel();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        stopAll();
        removePanel();
        instance = null;
        super.onDestroy();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    // ---------------- panel ----------------

    public void showPanel() {
        if (panel != null) return;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE0212121);
        bg.setCornerRadius(dp(24));
        panel.setBackground(bg);
        panel.setPadding(dp(6), dp(4), dp(6), dp(4));

        TextView handle = new TextView(this);
        handle.setText("☰");
        handle.setTextColor(Color.WHITE);
        handle.setTextSize(20);
        handle.setPadding(dp(8), 0, dp(8), 0);
        panel.addView(handle);

        panel.addView(btn("●", 0xFFE53935, v -> startRecording()));
        panel.addView(btn("■", Color.WHITE, v -> stopPressed()));
        panel.addView(btn("▶", 0xFF66BB6A, v -> startPlaying()));
        panel.addView(btn("✕", 0xFF9E9E9E, v -> { stopAll(); removePanel(); }));

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(12);
        status.setPadding(dp(6), 0, dp(6), 0);
        panel.addView(status);

        panelLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.x = dp(10);
        panelLp.y = dp(120);

        handle.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy; int ox, oy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = panelLp.x; oy = panelLp.y; return true;
                    case MotionEvent.ACTION_MOVE:
                        panelLp.x = ox + (int) (e.getRawX() - sx);
                        panelLp.y = oy + (int) (e.getRawY() - sy);
                        wm.updateViewLayout(panel, panelLp);
                        return true;
                }
                return false;
            }
        });

        wm.addView(panel, panelLp);
        setStatus();
    }

    private Button btn(String t, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextColor(color);
        b.setTextSize(18);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setOnClickListener(l);
        return b;
    }

    private void removePanel() {
        if (panel != null) { try { wm.removeView(panel); } catch (Exception ignored) { } panel = null; }
    }

    private void setStatus() {
        if (status == null) return;
        switch (state) {
            case RECORDING: status.setText("REC " + rec.moves.size()); break;
            case PLAYING:
                status.setText("▶ " + (playIndex + 1) + "/" + playing.moves.size() + " · #" + (loopNo + 1)
                        + (repeats > 0 ? "/" + repeats : "")); break;
            default:
                List<Store.Recording> all = Store.load(this);
                int s = Store.getSelected(this);
                status.setText(s >= 0 && s < all.size() ? all.get(s).name : "brak nagrań");
        }
    }

    private void setPanelTouchable(boolean touchable) {
        if (panel == null) return;
        if (touchable) panelLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else panelLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) { }
    }

    private void stopPressed() {
        if (state == State.RECORDING) stopRecording(true);
        else if (state == State.PLAYING) stopPlaying();
    }

    private void stopAll() {
        if (state == State.RECORDING) stopRecording(false);
        if (state == State.PLAYING) stopPlaying();
    }

    // ---------------- nagrywanie ----------------

    private void startRecording() {
        if (state != State.IDLE) return;
        state = State.RECORDING;
        rec = new Store.Recording();
        lastEnd = SystemClock.uptimeMillis();

        capture = new View(this);
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(0x10FF0000);
        frame.setStroke(dp(3), 0xAAE53935);
        capture.setBackground(frame);
        captureLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        captureLp.gravity = Gravity.TOP | Gravity.START;
        capture.setOnTouchListener((v, e) -> onCaptureTouch(e));
        wm.addView(capture, captureLp);

        // panel musi być nad warstwą nagrywania
        removePanel();
        showPanel();
        Toast.makeText(this, "Nagrywanie – klikaj i przewijaj normalnie", Toast.LENGTH_SHORT).show();
    }

    private boolean onCaptureTouch(MotionEvent e) {
        long now = SystemClock.uptimeMillis();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pts.clear(); pTimes.clear();
                downTime = e.getEventTime();
                addPoint(e.getRawX(), e.getRawY(), 0);
                return true;
            case MotionEvent.ACTION_MOVE:
                // getRawX dla punktów historycznych liczymy z przesunięcia okna
                float offX = e.getRawX() - e.getX(), offY = e.getRawY() - e.getY();
                for (int i = 0; i < e.getHistorySize(); i++) {
                    addPoint(e.getHistoricalX(i) + offX, e.getHistoricalY(i) + offY, e.getHistoricalEventTime(i) - downTime);
                }
                addPoint(e.getRawX(), e.getRawY(), e.getEventTime() - downTime);
                return true;
            case MotionEvent.ACTION_UP:
                addPoint(e.getRawX(), e.getRawY(), e.getEventTime() - downTime);
                Store.Move m = new Store.Move();
                int n = pts.size();
                m.xs = new float[n]; m.ys = new float[n]; m.ts = new long[n];
                for (int i = 0; i < n; i++) { m.xs[i] = pts.get(i)[0]; m.ys[i] = pts.get(i)[1]; m.ts[i] = pTimes.get(i); }
                long gestureLen = e.getEventTime() - downTime;
                m.delay = Math.max(0, (now - gestureLen) - lastEnd);
                rec.moves.add(m);
                setStatus();
                passThrough(m);
                return true;
            case MotionEvent.ACTION_CANCEL:
                pts.clear(); pTimes.clear();
                return true;
        }
        return true;
    }

    private void addPoint(float x, float y, long t) {
        if (!pTimes.isEmpty() && t <= pTimes.get(pTimes.size() - 1)) {
            // ten sam czas – zastąp ostatni punkt
            pts.set(pts.size() - 1, new float[]{x, y});
            return;
        }
        pts.add(new float[]{x, y});
        pTimes.add(t);
    }

    /** Przekaż nagrany ruch do aplikacji pod spodem. */
    private void passThrough(Store.Move m) {
        setCaptureTouchable(false);
        boolean ok = dispatch(m, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) { done(); }
            @Override public void onCancelled(GestureDescription g) { done(); }
            void done() {
                h.postDelayed(() -> {
                    lastEnd = SystemClock.uptimeMillis();
                    if (state == State.RECORDING) setCaptureTouchable(true);
                }, 40);
            }
        });
        if (!ok) { lastEnd = SystemClock.uptimeMillis(); setCaptureTouchable(true); }
    }

    private void setCaptureTouchable(boolean touchable) {
        if (capture == null) return;
        if (touchable) captureLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else captureLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { wm.updateViewLayout(capture, captureLp); } catch (Exception ignored) { }
    }

    private void stopRecording(boolean save) {
        if (capture != null) { try { wm.removeView(capture); } catch (Exception ignored) { } capture = null; }
        state = State.IDLE;
        if (save && rec != null && !rec.moves.isEmpty()) {
            rec.name = "Nagranie " + new SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()).format(new Date());
            Store.add(this, rec);
            Toast.makeText(this, "Zapisano: " + rec.name + " (" + rec.moves.size() + " ruchów)", Toast.LENGTH_SHORT).show();
        } else if (save) {
            Toast.makeText(this, "Nic nie nagrano", Toast.LENGTH_SHORT).show();
        }
        rec = null;
        setStatus();
    }

    // ---------------- odtwarzanie ----------------

    private boolean dispatch(Store.Move m, GestureResultCallback cb) {
        Path p = new Path();
        p.moveTo(Math.max(0, m.xs[0]), Math.max(0, m.ys[0]));
        for (int i = 1; i < m.xs.length; i++) p.lineTo(Math.max(0, m.xs[i]), Math.max(0, m.ys[i]));
        long dur = Math.min(m.duration(), GestureDescription.getMaxGestureDuration());
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, dur))
                .build();
        return dispatchGesture(g, cb, null);
    }

    private void startPlaying() {
        if (state != State.IDLE) return;
        List<Store.Recording> all = Store.load(this);
        int s = Store.getSelected(this);
        if (s < 0 || s >= all.size()) {
            Toast.makeText(this, "Najpierw nagraj ruchy (●) i zapisz (■)", Toast.LENGTH_SHORT).show();
            return;
        }
        playing = all.get(s);
        repeats = Store.getRepeats(this);
        pause = Store.getPause(this);
        playIndex = 0; loopNo = 0;
        state = State.PLAYING;
        setStatus();
        scheduleNext(Math.max(300, playing.moves.get(0).delay));
    }

    private void scheduleNext(long delay) {
        h.postDelayed(playStep, delay);
    }

    private final Runnable playStep = new Runnable() {
        @Override public void run() {
            if (state != State.PLAYING) return;
            setStatus();
            Store.Move m = playing.moves.get(playIndex);
            setPanelTouchable(false); // by gest nie trafił w panel
            boolean ok = dispatch(m, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription g) { next(); }
                @Override public void onCancelled(GestureDescription g) { next(); }
            });
            if (!ok) next();
        }
    };

    private void next() {
        setPanelTouchable(true);
        if (state != State.PLAYING) return;
        playIndex++;
        if (playIndex >= playing.moves.size()) {
            playIndex = 0;
            loopNo++;
            if (repeats > 0 && loopNo >= repeats) { stopPlaying(); return; }
            scheduleNext(pause + playing.moves.get(0).delay);
        } else {
            scheduleNext(playing.moves.get(playIndex).delay);
        }
    }

    private void stopPlaying() {
        h.removeCallbacks(playStep);
        state = State.IDLE;
        playing = null;
        setPanelTouchable(true);
        setStatus();
    }

    public void refresh() { if (state == State.IDLE) setStatus(); }
}
