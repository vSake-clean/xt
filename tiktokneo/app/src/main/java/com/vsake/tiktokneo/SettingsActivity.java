package com.vsake.tiktokneo;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Menu TikTok Premium: dodatkowe ustawienia TikTok Neo. */
public class SettingsActivity extends Activity {
    private static final int PINK = 0xFFFE2C55;
    private static final int GREY = 0xFF8A8B91;

    private TextView counter;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(20), dp(20), dp(32));

        TextView title = text(Prefs.MENU_LABEL, 26, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        Drawable crown = getDrawable(R.drawable.ic_premium);
        if (crown != null) {
            crown.setBounds(0, 0, dp(36), dp(36));
            title.setCompoundDrawables(crown, null, null, null);
            title.setCompoundDrawablePadding(dp(12));
        }
        title.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(title);
        TextView sub = text("Twoje dodatkowe funkcje TikToka", 14, GREY);
        sub.setPadding(0, dp(4), 0, 0);
        col.addView(sub);

        // --- Reklamy
        col.addView(section("Reklamy"));
        col.addView(toggle("Blokuj reklamy",
                "Reklamy są usuwane z danych feedu, zanim TikTok je pokaże, więc w ogóle "
                        + "ich nie widać i nie da się na nie przewinąć.",
                Prefs.blockAds(this), (b, on) -> Prefs.setBlockAds(this, on)));
        counter = text("", 14, GREY);
        counter.setPadding(0, dp(6), 0, 0);
        col.addView(counter);
        Button reset = button("Wyzeruj licznik", false, v -> {
            Prefs.resetBlocked(this);
            refreshCounter();
        });
        col.addView(reset, wrapTop(8));

        // --- Wygląd
        col.addView(section("Wygląd"));
        col.addView(toggle("Ukrywaj zachęty „Otwórz aplikację”",
                "Chowa przyciski i okienka namawiające do pobrania oficjalnej aplikacji.",
                Prefs.hidePrompts(this), (b, on) -> Prefs.setHidePrompts(this, on)));
        col.addView(toggle("Przycisk Premium na ekranie",
                "Okrągły przycisk z koroną nad TikTokiem otwiera to menu. Przeciągnij go palcem, "
                        + "żeby przesunąć. Menu Premium jest też w ☰ → TikTok Premium oraz po "
                        + "przytrzymaniu ikony aplikacji.",
                Prefs.showFab(this), (b, on) -> Prefs.setShowFab(this, on)));

        // --- Konto
        col.addView(section("Konto"));
        col.addView(text("Logujesz się w TikToku tak jak zawsze (Profil → Zaloguj się). "
                + "Polubienia, obserwowani i wiadomości są na Twoim koncie TikTok.", 14, GREY));
        col.addView(button("Odśwież TikToka", false, v -> {
            Prefs.requestReload(this);
            finish();
        }), wrapTop(12));
        col.addView(button("Wyloguj i wyczyść dane", true, v -> confirmClear()), wrapTop(10));

        // --- Informacje
        col.addView(section("O aplikacji"));
        col.addView(text("TikTok Neo " + version() + "\nWłasna aplikacja wyświetlająca stronę "
                + "tiktok.com z filtrem reklam. Nie jest wydana ani wspierana przez TikTok/ByteDance.",
                13, GREY));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.addView(col);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCounter();
    }

    private void refreshCounter() {
        counter.setText("Ukryto reklam: " + Prefs.blocked(this));
    }

    private void confirmClear() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Wylogować?")
                .setMessage("Usunie to logowanie i dane strony w TikTok Neo. Twoje konto TikTok "
                        + "zostaje bez zmian, po prostu zalogujesz się ponownie.")
                .setNegativeButton("Anuluj", null)
                .setPositiveButton("Wyloguj", (d, w) -> {
                    CookieManager.getInstance().removeAllCookies(null);
                    CookieManager.getInstance().flush();
                    WebStorage.getInstance().deleteAllData();
                    Prefs.requestReload(this);
                    Toast.makeText(this, "Wylogowano", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .show();
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- widoki

    private View section(String name) {
        TextView t = text(name.toUpperCase(), 13, PINK);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, dp(28), 0, dp(10));
        return t;
    }

    private View toggle(String label, String desc, boolean value, CompoundButton.OnCheckedChangeListener l) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(Color.WHITE);
        sw.setTextSize(17);
        sw.setChecked(value);
        sw.setOnCheckedChangeListener(l);
        sw.setMinHeight(dp(48));
        box.addView(sw);
        TextView d = text(desc, 14, GREY);
        box.addView(d);
        return box;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private Button button(String label, boolean danger, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(danger ? PINK : 0xFF2F2F33);
        g.setCornerRadius(dp(8));
        b.setBackground(g);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout.LayoutParams wrapTop(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(topDp);
        return lp;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
