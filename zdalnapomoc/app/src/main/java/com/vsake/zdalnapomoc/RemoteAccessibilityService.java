package com.vsake.zdalnapomoc;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Usługa dostępności wykonująca JAWNE polecenia zdalnego pomocnika:
 * dotknięcia, przewijanie, wpisywanie tekstu, akcje globalne, zrzut ekranu,
 * odczyt drzewa widoków. Działa tylko po włączeniu jej przez właściciela
 * w Ustawieniach i po uruchomieniu sesji w aplikacji.
 */
public class RemoteAccessibilityService extends AccessibilityService {

    private static RemoteAccessibilityService instance;

    public static RemoteAccessibilityService get() { return instance; }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Dowolny ruch/interakcja na ekranie zamyka górny pasek "Claude skończył pracować".
        if (event == null) return;
        switch (event.getEventType()) {
            case AccessibilityEvent.TYPE_VIEW_CLICKED:
            case AccessibilityEvent.TYPE_VIEW_LONG_CLICKED:
            case AccessibilityEvent.TYPE_VIEW_SCROLLED:
            case AccessibilityEvent.TYPE_VIEW_FOCUSED:
            case AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED:
            case AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:
            case AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:
            case AccessibilityEvent.TYPE_TOUCH_INTERACTION_START:
            case AccessibilityEvent.TYPE_GESTURE_DETECTION_START:
                OverlayManager.get(this).onScreenActivity();
                break;
            default:
                break;
        }
    }

    @Override public void onInterrupt() { }

    // ---- Gesty ----

    public void tap(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 60))
                .build();
        dispatchGesture(g, null, null);
    }

    public void longPress(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 700))
                .build();
        dispatchGesture(g, null, null);
    }

    public void swipe(float x1, float y1, float x2, float y2, long dur) {
        if (dur <= 0) dur = 300;
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, dur))
                .build();
        dispatchGesture(g, null, null);
    }

    // ---- Akcje globalne ----

    public boolean globalKey(String key) {
        switch (key) {
            case "back":    return performGlobalAction(GLOBAL_ACTION_BACK);
            case "home":    return performGlobalAction(GLOBAL_ACTION_HOME);
            case "recents": return performGlobalAction(GLOBAL_ACTION_RECENTS);
            case "notifications": return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
            case "quicksettings": return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
            case "power": return performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
            case "lock":
                if (Build.VERSION.SDK_INT >= 28) return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
                return false;
            default: return false;
        }
    }

    // ---- Wpisywanie tekstu w aktywne pole ----

    public boolean setText(String text) {
        AccessibilityNodeInfo node = findFocusedEditable();
        if (node == null) return false;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        node.recycle();
        return ok;
    }

    /** Zatwierdzenie pola (np. wyszukiwanie) – odpowiednik Enter/IME action. */
    public boolean imeEnter() {
        AccessibilityNodeInfo node = findFocusedEditable();
        if (node == null) return false;
        boolean ok = false;
        if (Build.VERSION.SDK_INT >= 30) {
            ok = node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
        }
        node.recycle();
        return ok;
    }

    private AccessibilityNodeInfo findFocusedEditable() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f != null && f.isEditable()) return f;
        // Zapas: pierwsze edytowalne pole na ekranie.
        AccessibilityNodeInfo editable = firstEditable(root);
        return editable;
    }

    private AccessibilityNodeInfo firstEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo r = firstEditable(node.getChild(i));
            if (r != null) return r;
        }
        return null;
    }

    // ---- Znajdź element po tekście i dotknij jego środka ----

    public boolean tapByText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        List<AccessibilityNodeInfo> hits = root.findAccessibilityNodeInfosByText(text);
        if (hits == null || hits.isEmpty()) return false;
        AccessibilityNodeInfo target = hits.get(0);
        // Wejdź w górę po klikalnego rodzica.
        AccessibilityNodeInfo clickable = target;
        while (clickable != null && !clickable.isClickable()) {
            clickable = clickable.getParent();
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }
        // Zapas: dotknij środka widocznego prostokąta.
        Rect r = new Rect();
        target.getBoundsInScreen(r);
        if (r.width() > 0 && r.height() > 0) {
            tap(r.exactCenterX(), r.exactCenterY());
            return true;
        }
        return false;
    }

    // ---- Zrzut drzewa widoków (do "wyszukaj coś w aplikacji") ----

    public JSONArray dumpTree() {
        JSONArray out = new JSONArray();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return out;
        collect(root, out, 0);
        return out;
    }

    private void collect(AccessibilityNodeInfo node, JSONArray out, int depth) {
        if (node == null || depth > 40) return;
        CharSequence text = node.getText();
        CharSequence desc = node.getContentDescription();
        boolean interesting = (text != null && text.length() > 0)
                || (desc != null && desc.length() > 0)
                || node.isClickable() || node.isEditable();
        if (interesting) {
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            try {
                JSONObject o = new JSONObject();
                if (text != null && text.length() > 0) o.put("text", text.toString());
                if (desc != null && desc.length() > 0) o.put("desc", desc.toString());
                if (node.isClickable()) o.put("click", true);
                if (node.isEditable()) o.put("edit", true);
                o.put("cx", r.exactCenterX());
                o.put("cy", r.exactCenterY());
                o.put("b", r.left + "," + r.top + "," + r.right + "," + r.bottom);
                out.put(o);
            } catch (Exception ignored) { }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collect(node.getChild(i), out, depth + 1);
        }
    }

    // ---- Zrzut ekranu (Android 11+) ----

    public interface ShotCallback { void onShot(Bitmap bmp); }

    public void screenshot(final ShotCallback cb) {
        if (Build.VERSION.SDK_INT < 30) { cb.onShot(null); return; }
        takeScreenshot(Display.DEFAULT_DISPLAY, Executors.newSingleThreadExecutor(),
                new TakeScreenshotCallback() {
                    @Override
                    public void onSuccess(ScreenshotResult result) {
                        try {
                            HardwareBuffer buffer = result.getHardwareBuffer();
                            Bitmap bmp = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                            Bitmap copy = (bmp == null) ? null
                                    : bmp.copy(Bitmap.Config.ARGB_8888, false);
                            buffer.close();
                            cb.onShot(copy);
                        } catch (Exception e) {
                            cb.onShot(null);
                        }
                    }
                    @Override
                    public void onFailure(int errorCode) { cb.onShot(null); }
                });
    }
}
