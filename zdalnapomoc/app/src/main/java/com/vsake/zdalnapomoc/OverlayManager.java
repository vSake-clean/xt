package com.vsake.zdalnapomoc;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Nakładki rysowane nad innymi aplikacjami (wymaga uprawnienia
 * "Wyświetlanie nad innymi aplikacjami"):
 *  - górny pasek "Claude skończył pracować" znikający przy dowolnej interakcji/ruchu,
 *  - panel z tekstem lub obrazem na środku (dotknij, by zamknąć).
 */
public class OverlayManager {

    private static OverlayManager INSTANCE;
    private final Context ctx;
    private final WindowManager wm;
    private final Handler main = new Handler(Looper.getMainLooper());

    private View banner;
    private long bannerShownAt = 0;
    private View panel;
    private TouchMarkerView markers;

    private OverlayManager(Context c) {
        ctx = c.getApplicationContext();
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    public static synchronized OverlayManager get(Context c) {
        if (INSTANCE == null) INSTANCE = new OverlayManager(c);
        return INSTANCE;
    }

    private int type() { return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY; }
    private int dp(int v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }

    // ---------------- ZNACZNIKI DOTKNIĘĆ (gdzie i co klika) ----------------

    private void ensureMarkerLayer() {
        if (markers != null) return;
        TouchMarkerView v = new TouchMarkerView(ctx);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        try { wm.addView(v, lp); markers = v; } catch (Exception ignored) { }
    }

    public void showTap(final float x, final float y, final String label, final boolean longPress) {
        main.post(() -> {
            ensureMarkerLayer();
            if (markers != null) markers.addTap(x, y, label, longPress);
        });
    }

    public void showSwipe(final float x1, final float y1, final float x2, final float y2) {
        main.post(() -> {
            ensureMarkerLayer();
            if (markers != null) markers.addSwipe(x1, y1, x2, y2);
        });
    }

    private void removeMarkersNow() {
        if (markers != null) {
            try { wm.removeView(markers); } catch (Exception ignored) { }
            markers = null;
        }
    }

    // ---------------- GÓRNY PASEK ----------------

    public void showBanner(final String text) {
        main.post(() -> {
            removeBannerNow();
            TextView tv = new TextView(ctx);
            tv.setText(text);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(16f);
            tv.setGravity(Gravity.CENTER);
            int p = dp(14);
            tv.setPadding(p, p, p, p);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#F01565C0"));
            bg.setCornerRadius(dp(16));
            tv.setBackground(bg);

            FrameLayout root = new FrameLayout(ctx);
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT);
            flp.setMargins(dp(10), 0, dp(10), 0);
            root.addView(tv, flp);

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP;
            lp.y = dp(36); // poniżej paska stanu

            // Dowolne dotknięcie (paska lub poza nim) zamyka pasek.
            root.setOnTouchListener((v, ev) -> { removeBanner(); return false; });

            try {
                wm.addView(root, lp);
                banner = root;
                bannerShownAt = SystemClock.uptimeMillis();
            } catch (Exception ignored) { }
        });
    }

    public boolean bannerActive() { return banner != null; }

    /** Wołane z usługi dostępności przy jakimkolwiek ruchu/interakcji na ekranie. */
    public void onScreenActivity() {
        // krótka karencja, by sam pokaz paska go nie zamknął
        if (banner != null && SystemClock.uptimeMillis() - bannerShownAt > 700) {
            removeBanner();
        }
    }

    public void removeBanner() { main.post(this::removeBannerNow); }

    private void removeBannerNow() {
        if (banner != null) {
            try { wm.removeView(banner); } catch (Exception ignored) { }
            banner = null;
        }
    }

    // ---------------- PANEL: TEKST ----------------

    public void showText(final String text, final int secs) {
        main.post(() -> {
            removePanelNow();
            ScrollView sv = new ScrollView(ctx);
            TextView tv = new TextView(ctx);
            tv.setText(text);
            tv.setTextColor(Color.parseColor("#111827"));
            tv.setTextSize(16f);
            int p = dp(18);
            tv.setPadding(p, p, p, p);
            sv.addView(tv);
            showPanel(sv, secs);
        });
    }

    // ---------------- PANEL: OBRAZ ----------------

    public void showImage(final Bitmap bmp, final int secs) {
        main.post(() -> {
            removePanelNow();
            ImageView iv = new ImageView(ctx);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setMaxWidth(dp(320));
            iv.setMaxHeight(dp(480));
            int p = dp(8);
            iv.setPadding(p, p, p, p);
            showPanel(iv, secs);
        });
    }

    private void showPanel(View content, int secs) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), Color.parseColor("#1565C0"));
        card.setBackground(bg);
        card.addView(content);

        TextView hint = new TextView(ctx);
        hint.setText("dotknij, aby zamknąć");
        hint.setTextColor(Color.parseColor("#6B7280"));
        hint.setTextSize(12f);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(2), 0, dp(10));
        card.addView(hint);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.CENTER;
        lp.width = (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.86f);

        card.setOnClickListener(v -> removePanel());
        try {
            wm.addView(card, lp);
            panel = card;
            if (secs > 0) main.postDelayed(this::removePanelNow, secs * 1000L);
        } catch (Exception ignored) { }
    }

    public void removePanel() { main.post(this::removePanelNow); }

    private void removePanelNow() {
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
        }
    }

    public void clearAll() {
        main.post(() -> { removeBannerNow(); removePanelNow(); removeMarkersNow(); });
    }
}
