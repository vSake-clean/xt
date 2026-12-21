package com.vsake.evkalkulator;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    static final int BG = 0xFF12161E, CARD = 0xFF1C2230, ACCENT = 0xFFFFB020, TXT = 0xFFE8ECF2, SUB = 0xFF8A94A6,
            WARN = 0xFFFF7043;

    private SharedPreferences prefs;
    private Spinner type;
    private Seg motorSeg, unitSeg, modeSeg;
    private EditText volts, wFront, wRear, batA, ctrlA, wheel, ah, rider, vehMass;
    private TextView wFrontLabel;
    private View wRearRow, riderRow, vehRow;
    private LinearLayout results;
    private boolean loading;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("ev", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(32));
        sv.addView(root);

        TextView title = text("⚡ EV Kalkulator", 24, TXT, true);
        root.addView(title);
        root.addView(text("Prędkość, przyspieszenie, moment i zasięg", 13, SUB, false));

        // ---------- pojazd ----------
        LinearLayout c1 = card(root, "Pojazd");
        type = new Spinner(this);
        String[] names = new String[Physics.PRESETS.length];
        for (int i = 0; i < names.length; i++) names[i] = Physics.PRESETS[i].name;
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, cv, parent);
                t.setTextColor(TXT); t.setTextSize(16); return t;
            }
        };
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        type.setAdapter(ad);
        type.setBackground(box(0xFF262E3E));
        type.setPadding(dp(8), dp(10), dp(8), dp(10));
        c1.addView(type);
        modeSeg = new Seg(new String[]{"🛞 Koło w powietrzu", "🧍 Z obciążeniem"});
        c1.addView(spaced(modeSeg.view));
        riderRow = field(c1, "Twoja waga", "kg", false);
        rider = last;
        vehRow = field(c1, "Waga pojazdu", "kg", true);
        vehMass = last;

        // ---------- bateria ----------
        LinearLayout c2 = card(root, "Bateria");
        field(c2, "Napięcie baterii", "V", false); volts = last;
        field(c2, "Prąd maks. baterii", "A", true); batA = last;
        field(c2, "Pojemność (do zasięgu)", "Ah", true); ah = last;

        // ---------- silnik ----------
        LinearLayout c3 = card(root, "Silnik i kontroler");
        motorSeg = new Seg(new String[]{"Przód", "Tył", "Dwa silniki"});
        c3.addView(motorSeg.view);
        unitSeg = new Seg(new String[]{"W", "kW"});
        LinearLayout ur = new LinearLayout(this);
        ur.setGravity(Gravity.CENTER_VERTICAL);
        ur.addView(text("Jednostka mocy", 14, SUB, false), new LinearLayout.LayoutParams(0, -2, 1));
        ur.addView(unitSeg.view, new LinearLayout.LayoutParams(dp(130), -2));
        c3.addView(spaced(ur));
        View fr = field(c3, "Moc silnika", "W", false); wFront = last;
        wFrontLabel = (TextView) ((LinearLayout) fr).getChildAt(0);
        wRearRow = field(c3, "Moc silnika tył", "W", false); wRear = last;
        field(c3, "Prąd kontrolera (na silnik)", "A", true); ctrlA = last;
        field(c3, "Rozmiar koła", "cal", true); wheel = last;

        // ---------- wyniki ----------
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);

        setContentView(sv);

        load();
        Runnable r = this::recalc;
        modeSeg.listener = r; motorSeg.listener = r; unitSeg.listener = r;
        type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { recalc(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        recalc();
    }

    // ================= obliczenia =================

    private void recalc() {
        if (loading) return;
        Physics.Preset p = Physics.PRESETS[type.getSelectedItemPosition()];
        boolean air = modeSeg.sel == 0, dual = motorSeg.sel == 2, kw = unitSeg.sel == 1;
        riderRow.setVisibility(air ? View.GONE : View.VISIBLE);
        vehRow.setVisibility(air ? View.GONE : View.VISIBLE);
        wRearRow.setVisibility(dual ? View.VISIBLE : View.GONE);
        wFrontLabel.setText(dual ? "Moc silnika przód" : motorSeg.sel == 0 ? "Moc silnika (przód)" : "Moc silnika (tył)");
        String u = kw ? "kW" : "W";
        unitOf(wFront, u); unitOf(wRear, u);
        vehMass.setHint("np. " + fmt(p.mass, 0) + " (domyślnie)");
        wheel.setHint(fmt(p.wheelIn, p.wheelIn % 1 == 0 ? 0 : 1) + " (domyślnie)");

        Physics.Input in = new Physics.Input();
        in.p = p; in.air = air; in.motors = motorSeg.sel;
        in.volts = num(volts);
        double mul = kw ? 1000 : 1;
        in.wFront = num(wFront) * mul;
        in.wRear = dual ? num(wRear) * mul : 0;
        if (in.motors == Physics.REAR) in.wRear = in.wFront;
        in.batA = num(batA); in.ctrlA = num(ctrlA); in.wheelIn = num(wheel); in.ah = num(ah);
        in.rider = num(rider); in.vehMass = num(vehMass);
        if (!air && in.rider <= 0) in.rider = 80;
        save();
        show(Physics.compute(in), in);
    }

    private void show(Physics.Result r, Physics.Input in) {
        results.removeAllViews();
        if (r.error != null) {
            LinearLayout c = card(results, "Wynik");
            c.addView(text(r.error, 15, SUB, false));
            return;
        }
        // --- prędkość ---
        LinearLayout c = card(results, in.air ? "Wynik: koło w powietrzu" : "Wynik: z obciążeniem");
        TextView big = text(fmt(r.vTop * 3.6, 0) + " km/h", 44, ACCENT, true);
        c.addView(big);
        c.addView(text(in.air ? "maks. prędkość koła bez obciążenia" :
                "prędkość maksymalna na płaskim (masa " + fmt(r.massTotal, 0) + " kg" +
                        (num(rider) <= 0 ? ", przyjęto 80 kg kierowcy" : "") + ")", 13, SUB, false));
        if (in.air) c.addView(text("Z obciążeniem: przełącz tryb, żeby policzyć z wagą.", 12, SUB, false));
        row(c, "Moc z baterii (szczyt)", fmt(r.peElec, 0) + " W");
        row(c, "Moc na kole (~85%)", fmt(r.pMech, 0) + " W");
        row(c, "Prąd z baterii (szczyt)", fmt(r.battCurrent, 1) + " A" +
                (in.ah > 0 ? "  (" + fmt(r.battCurrent / in.ah, 1) + "C)" : ""));
        row(c, "Obroty koła przy maks.", fmt(r.rpmTop, 0) + " obr/min");
        if (!in.air) row(c, "Szac. prędkość bez obciążenia", fmt(r.vNl * 3.6, 0) + " km/h");

        // --- przyspieszenie ---
        LinearLayout a = card(results, "Przyspieszenie");
        if (r.times.isEmpty()) a.addView(text("Za mała prędkość maksymalna, żeby pokazać progi.", 13, SUB, false));
        for (double[] t : r.times) row(a, "0 – " + fmt(t[0], 0) + " km/h", time(t[1]));
        if (r.t90 > 0) row(a, "do 90% maks. (" + fmt(r.vTop * 3.6 * 0.9, 0) + " km/h)", time(r.t90));
        if (r.t100m > 0) row(a, "100 m ze startu", time(r.t100m));
        if (in.air) a.addView(text("W powietrzu koło rozpędza się prawie natychmiast. Kontroler zwykle łagodzi start, "
                + "więc w praktyce trwa to około 1–3 s.", 12, SUB, false));
        ChartView ch = new ChartView(this);
        ch.setData(r.sT, r.sV, (float) (r.vTop * 3.6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(220));
        lp.topMargin = dp(12);
        a.addView(ch, lp);
        a.addView(text("Prędkość [km/h] w funkcji czasu", 12, SUB, false));

        // --- moment ---
        LinearLayout m = card(results, "Moment i siła na kole");
        row(m, "Siła ciągu przy starcie", fmt(r.fStart, 0) + " N");
        row(m, "Moment na kole przy starcie", fmt(r.torqueStart, 0) + " Nm");
        if (r.motorTorqueStart.length == 2) {
            row(m, "  silnik przód", fmt(r.motorTorqueStart[0], 0) + " Nm");
            row(m, "  silnik tył", fmt(r.motorTorqueStart[1], 0) + " Nm");
        }
        row(m, "Siła przy prędkości maks.", fmt(r.fTop, 0) + " N");
        row(m, "Moment przy prędkości maks.", fmt(r.torqueTop, 1) + " Nm");
        row(m, "Koło", fmt(r.wheelIn, r.wheelIn % 1 == 0 ? 0 : 1) + "\" (" + fmt(r.wheelIn * 2.54, 1) + " cm)");
        if (r.tractionLimited) m.addView(note("Start ograniczony przyczepnością: koło by buksowało przy pełnej mocy."));

        // --- zasięg ---
        LinearLayout z = card(results, "Szacowany zasięg");
        if (in.air) z.addView(text("Zasięg liczę tylko w trybie „Z obciążeniem”.", 13, SUB, false));
        else if (in.ah <= 0) z.addView(text("Wpisz pojemność baterii (Ah), żeby policzyć zasięg.", 13, SUB, false));
        else {
            z.addView(text("Energia użyteczna: " + fmt(r.whUsable, 0) + " Wh (90% z " + fmt(in.volts * in.ah, 0) + " Wh)", 13, SUB, false));
            for (double[] x : r.range)
                row(z, "stałe " + fmt(x[0], 0) + " km/h  ·  " + fmt(x[1], 1) + " Wh/km", fmt(x[2], 0) + " km");
            z.addView(text("Płasko, bez wiatru i bez hamowania. W mieście zwykle 20–40% mniej.", 12, SUB, false));
        }

        // --- uwagi ---
        LinearLayout u = card(results, "Uwagi");
        for (String s : r.notes) u.addView(note(s));
        u.addView(text("Wyniki to szacunek. Bez KV silnika prędkość jest liczona z mocy i oporów "
                + "(powietrze, toczenie). Prawdziwe wartości zależą od uzwojenia silnika, ustawień "
                + "kontrolera, opon i pozycji kierowcy. Sprawność napędu przyjęta na 85%.", 12, SUB, false));
    }

    // ================= zapis =================

    private void save() {
        SharedPreferences.Editor e = prefs.edit();
        e.putInt("type", type.getSelectedItemPosition());
        e.putInt("mode", modeSeg.sel); e.putInt("motor", motorSeg.sel); e.putInt("unit", unitSeg.sel);
        EditText[] f = fields();
        for (int i = 0; i < f.length; i++) e.putString("f" + i, f[i].getText().toString());
        e.apply();
    }

    private void load() {
        loading = true;
        type.setSelection(prefs.getInt("type", 0));
        modeSeg.select(prefs.getInt("mode", 1));
        motorSeg.select(prefs.getInt("motor", 1));
        unitSeg.select(prefs.getInt("unit", 0));
        EditText[] f = fields();
        for (int i = 0; i < f.length; i++) f[i].setText(prefs.getString("f" + i, ""));
        loading = false;
    }

    private EditText[] fields() {
        return new EditText[]{volts, wFront, wRear, batA, ctrlA, wheel, ah, rider, vehMass};
    }

    // ================= UI helpers =================

    private EditText last;

    private View field(LinearLayout parent, String label, String unit, boolean optional) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, 0);
        TextView l = text(label + (optional ? "  · opcjonalnie" : ""), 13, SUB, false);
        row.addView(l);
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackground(box(0xFF262E3E));
        h.setPadding(dp(12), 0, dp(12), 0);
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setTextColor(TXT); e.setHintTextColor(0xFF5A6476); e.setTextSize(18);
        e.setBackgroundColor(Color.TRANSPARENT);
        e.setSingleLine(true);
        e.setHint(optional ? "—" : "");
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { recalc(); }
        });
        h.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        TextView u = text(unit, 15, SUB, true);
        e.setTag(u);
        h.addView(u);
        row.addView(h, new LinearLayout.LayoutParams(-1, -2));
        parent.addView(row);
        last = e;
        return row;
    }

    private void unitOf(EditText e, String u) { ((TextView) e.getTag()).setText(u); }

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(box(CARD));
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        parent.addView(c, lp);
        TextView t = text(title.toUpperCase(Locale.ROOT), 12, ACCENT, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, 0, 0, dp(6));
        c.addView(t);
        return c;
    }

    private void row(LinearLayout parent, String k, String v) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, dp(7), 0, dp(7));
        r.addView(text(k, 15, SUB, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = text(v, 16, TXT, true);
        val.setGravity(Gravity.END);
        r.addView(val);
        parent.addView(r);
    }

    private TextView note(String s) {
        TextView t = text("⚠ " + s, 13, WARN, false);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private View spaced(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable box(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(12));
        return g;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private static double num(EditText e) {
        try { return Double.parseDouble(e.getText().toString().trim().replace(',', '.')); }
        catch (Exception ex) { return 0; }
    }

    private static String fmt(double v, int dec) { return Physics.fmt(v, dec); }

    private static String time(double s) { return s < 1 ? fmt(s, 2) + " s" : s < 20 ? fmt(s, 1) + " s" : fmt(s, 0) + " s"; }

    /** Przełącznik segmentowy. */
    class Seg {
        final LinearLayout view;
        final TextView[] items;
        int sel;
        Runnable listener;

        Seg(String[] labels) {
            view = new LinearLayout(MainActivity.this);
            view.setBackground(box(0xFF262E3E));
            view.setPadding(dp(3), dp(3), dp(3), dp(3));
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView t = text(labels[i], 14, SUB, true);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(6), dp(10), dp(6), dp(10));
                t.setOnClickListener(v -> { select(idx); if (listener != null) listener.run(); });
                items[i] = t;
                view.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            select(0);
        }

        void select(int i) {
            sel = Math.max(0, Math.min(items.length - 1, i));
            for (int k = 0; k < items.length; k++) {
                boolean on = k == sel;
                items[k].setTextColor(on ? 0xFF12161E : SUB);
                items[k].setBackground(on ? box(ACCENT) : null);
            }
        }
    }
}
