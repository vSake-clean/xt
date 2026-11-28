package com.vsake.zdalnapomoc;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import android.app.Activity;

/**
 * Ekran zgody i sterowania sesją. Jawnie opisuje, co robi aplikacja,
 * pokazuje kod sesji, pozwala włączyć usługę dostępności oraz
 * uruchomić/zatrzymać sesję.
 */
public class MainActivity extends Activity {

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView status, accState, codeView, overlayState;
    private Store store;
    private Runnable ticker;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        store.ensure();

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        }

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        addTitle(root, "Zdalna Pomoc");
        addPara(root,
            "To narzędzie JAWNEJ zdalnej pomocy — jak TeamViewer QuickSupport. " +
            "Po włączeniu usługi i uruchomieniu sesji zaufana osoba może zdalnie " +
            "dotykać ekranu, przewijać, wpisywać tekst i robić zrzuty ekranu Twojego " +
            "telefonu. Dopóki sesja trwa, w pasku powiadomień widnieje trwałe " +
            "powiadomienie „● Trwa zdalna sesja pomocy”. Możesz ją zatrzymać w każdej chwili.");

        addHeader(root, "1. Kod sesji (przekaż go zaufanej osobie)");
        codeView = new TextView(this);
        codeView.setTypeface(Typeface.MONOSPACE);
        codeView.setTextSize(16);
        codeView.setPadding(dp(12), dp(12), dp(12), dp(12));
        codeView.setBackgroundColor(Color.parseColor("#EEF3FB"));
        root.addView(codeView);

        LinearLayout codeBtns = new LinearLayout(this);
        codeBtns.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(codeBtns);
        addBtn(codeBtns, "Kopiuj kod", v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("kod", codeText()));
            toast("Skopiowano");
        });
        addBtn(codeBtns, "Nowy kod", v -> {
            store.regenerate();
            refresh();
            toast("Wygenerowano nowy kod");
        });

        addHeader(root, "2. Usługa dostępności");
        accState = new TextView(this);
        accState.setPadding(0, dp(4), 0, dp(8));
        root.addView(accState);
        addBtn(root, "Otwórz ustawienia dostępności", v ->
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        addHeader(root, "3. Wyświetlanie nad aplikacjami (napisy/obrazki)");
        addPara(root, "Pozwala pokazywać na Twoim ekranie tekst, obrazki oraz pasek " +
            "„✓ Claude skończył pracować”. Bez tego sterowanie nadal działa.");
        overlayState = new TextView(this);
        overlayState.setPadding(0, dp(4), 0, dp(8));
        root.addView(overlayState);
        addBtn(root, "Zezwól na wyświetlanie nad aplikacjami", v -> {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()));
            try { startActivity(i); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
        });

        addHeader(root, "4. Sesja");
        addBtn(root, "▶ Uruchom sesję", v -> {
            if (!isAccessibilityOn()) { toast("Najpierw włącz usługę dostępności"); return; }
            Intent i = new Intent(this, ControlService.class);
            startForegroundService(i);
            toast("Sesja uruchomiona");
            h.postDelayed(this::refresh, 500);
        });
        addBtn(root, "■ Zatrzymaj sesję", v -> {
            Intent i = new Intent(this, ControlService.class).setAction("STOP");
            startService(i);
            toast("Sesja zatrzymana");
            h.postDelayed(this::refresh, 500);
        });

        addHeader(root, "Stan");
        status = new TextView(this);
        status.setPadding(0, dp(4), 0, dp(8));
        root.addView(status);

        addPara(root,
            "Prywatność: łączność idzie przez publiczny serwer ntfy.sh. Kod sesji jest " +
            "Twoim sekretem — udostępnij go tylko zaufanej osobie i wygeneruj nowy po " +
            "zakończeniu. Zatrzymanie sesji lub wyłączenie usługi dostępności natychmiast " +
            "odbiera zdalny dostęp.");

        setContentView(sv);
        refresh();
    }

    private String codeText() {
        return "Kod: " + store.base().substring(3) + "\n" +
               "Temat: " + store.base() + "\n" +
               "Token: " + store.token();
    }

    private void refresh() {
        codeView.setText(codeText());
        boolean acc = isAccessibilityOn();
        accState.setText(acc ? "✓ Usługa dostępności: WŁĄCZONA"
                             : "✗ Usługa dostępności: wyłączona");
        accState.setTextColor(acc ? Color.parseColor("#1B7F2E") : Color.parseColor("#B00020"));
        boolean ov = Settings.canDrawOverlays(this);
        overlayState.setText(ov ? "✓ Wyświetlanie nad aplikacjami: WŁĄCZONE"
                               : "✗ Wyświetlanie nad aplikacjami: wyłączone");
        overlayState.setTextColor(ov ? Color.parseColor("#1B7F2E") : Color.parseColor("#B00020"));
        String st = ControlService.running
                ? "● Sesja AKTYWNA\n" + ControlService.lastEvent
                : "○ Sesja nieaktywna";
        status.setText(st);
        status.setTextColor(ControlService.running ? Color.parseColor("#1565C0") : Color.DKGRAY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ticker = new Runnable() {
            @Override public void run() { refresh(); h.postDelayed(this, 1000); }
        };
        h.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (ticker != null) h.removeCallbacks(ticker);
    }

    private boolean isAccessibilityOn() {
        if (RemoteAccessibilityService.get() != null) return true;
        String flat = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(flat)) return false;
        return flat.contains(getPackageName() + "/" +
                RemoteAccessibilityService.class.getName());
    }

    // ---- pomocnicze budowanie UI ----

    private void addTitle(LinearLayout p, String t) {
        TextView tv = new TextView(this);
        tv.setText(t); tv.setTextSize(24); tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(8));
        p.addView(tv);
    }
    private void addHeader(LinearLayout p, String t) {
        TextView tv = new TextView(this);
        tv.setText(t); tv.setTextSize(17); tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(16), 0, dp(4));
        p.addView(tv);
    }
    private void addPara(LinearLayout p, String t) {
        TextView tv = new TextView(this);
        tv.setText(t); tv.setTextSize(14); tv.setLineSpacing(dp(2), 1f);
        tv.setPadding(0, dp(8), 0, dp(4));
        p.addView(tv);
    }
    private void addBtn(LinearLayout p, String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (p.getOrientation() == LinearLayout.HORIZONTAL) {
            lp.weight = 1; lp.setMargins(dp(2), 0, dp(2), 0);
            b.setLayoutParams(lp);
        }
        p.addView(b);
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
