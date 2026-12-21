package com.vsake.evkalkulator;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Cały interfejs (budowany w kodzie). Styl: karta danych technicznych.
 * Jeden kolor akcentu, cienkie linie, kwadratowe rogi, bez kart, ikon, gradientów i cieni.
 */
public class Screen {
    static final String[] SHORT = {"Hulajnoga", "Rower", "Skuter", "Gokart"};
    static final int[] VEH = {Icons.SCOOTER, Icons.BIKE, Icons.MOTO, Icons.KART};

    static final double[][] VOLTS = {{36, 48, 52, 60, 72, 84}, {24, 36, 48, 52}, {48, 60, 72, 84, 96}, {24, 36, 48, 60, 72}};
    static final double[][] POWER = {{250, 350, 500, 800, 1000, 1200, 1600, 2000, 3000},
            {250, 350, 500, 750, 1000, 1500, 2000, 3000}, {1000, 1500, 2000, 3000, 4000, 5000, 8000, 10000},
            {500, 1000, 1500, 2000, 3000, 4000, 5000}};
    static final double[][] CTRL = {{15, 20, 25, 30, 35, 40, 50, 60}, {10, 15, 18, 20, 25, 30},
            {40, 50, 70, 80, 100, 150, 200}, {30, 40, 50, 60, 80, 100}};
    static final double[][] WHEEL = {{8, 8.5, 9, 10, 11, 12, 13}, {16, 20, 24, 26, 27.5, 28, 29},
            {10, 12, 13, 14, 16, 17, 19}, {5, 6, 8, 10, 11}};
    static final double[][] MASS = {{12, 15, 20, 25, 30, 35}, {18, 22, 25, 28, 32}, {60, 80, 100, 120, 150},
            {30, 40, 50, 60, 80}};
    static final double[] BAT_A = {15, 20, 25, 30, 40, 50, 60, 80};
    static final double[] AH = {7.8, 10, 13, 15, 18, 20, 26, 30, 40};

    final Context c;
    final FrameLayout root;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable recalcLater = this::recalc;
    private boolean loading;

    private final ScrollView scroll;
    private final LinearLayout content, results, summary;
    private LinearLayout loadSection, sticky;
    private View heroEnd;
    private GaugeView gauge;
    private TextView heroSub, stickySpeed, stickyInfo;
    private boolean stickyShown;

    private int vehicle;
    private SegView modeSeg, vehSeg, motorSeg, unitSeg;
    private VehicleView vview;
    private InputRow volts, batA, ah, wFront, wRear, ctrlA, wheel, vehMass;
    private SliderView rider;
    private TextView riderVal;
    private final ChartView chart;

    public Screen(Context c, SharedPreferences prefs) {
        this.c = c;
        this.prefs = prefs;
        root = new FrameLayout(c);
        root.setBackgroundColor(T.BG);

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = vbox();
        content.setPadding(dp(20), dp(22), dp(20), dp(44));
        scroll.addView(content);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        chart = new ChartView(c);

        buildHeader();
        summary = vbox();
        buildHero();
        buildVehicle();
        buildBattery();
        buildMotor();
        buildLoad();

        TextView rt = T.text(c, "Wyniki", 30, T.TXT, T.COND_B);
        rt.setPadding(0, dp(40), 0, 0);
        content.addView(rt);
        TextView rs = T.text(c, "Szczegóły dla wpisanej konfiguracji.", 13.5f, T.SUB, T.REG);
        rs.setPadding(0, dp(8), 0, 0);
        content.addView(rs);
        results = vbox();
        content.addView(results);

        buildSticky();
        load();
        recalc();
    }

    /** Do zrzutów ekranu: sama treść, bez przewijania. */
    View contentForSnapshot() {
        scroll.removeView(content);
        return content;
    }

    // ============================================================ budowa

    private void buildHeader() {
        content.addView(T.caps(c, "EV Kalkulator", T.ACCENT));
        TextView t = T.text(c, "Osiągi pojazdu elektrycznego", 26, T.TXT, T.COND_B);
        t.setPadding(0, dp(8), 0, 0);
        content.addView(t);
        TextView s = T.text(c, "Wpisz dane baterii i silnika. Wyniki liczą się na bieżąco.", 13.5f, T.SUB, T.REG);
        s.setPadding(0, dp(8), 0, 0);
        s.setLineSpacing(dp(2), 1f);
        content.addView(s);
    }

    private void buildHero() {
        modeSeg = new SegView(c, new String[]{"Koło w powietrzu", "Z obciążeniem"}, 42, 14.5f);
        modeSeg.setListener(i -> { onModeChanged(); recalc(); });
        content.addView(modeSeg, margins(-1, -2, 22));

        gauge = new GaugeView(c);
        content.addView(gauge, margins(-1, -2, 8));

        heroSub = T.text(c, "", 13.5f, T.SUB, T.REG);
        heroSub.setGravity(Gravity.CENTER);
        content.addView(heroSub, new LinearLayout.LayoutParams(-1, -2));

        content.addView(summary, margins(-1, -2, 18));
        heroEnd = summary;
    }

    private void buildVehicle() {
        LinearLayout s = section("01", "Pojazd", null);
        vehSeg = new SegView(c, SHORT, 40, 14);
        vehSeg.setListener(i -> { vehicle = i; onVehicleChanged(); recalc(); });
        s.addView(vehSeg, margins(-1, -2, 14));

        vview = new VehicleView(c);
        vview.setListener(m -> { motorSeg.select(m, true); onMotorsChanged(); recalc(); });
        s.addView(vview, margins(-1, -2, 12));

        motorSeg = new SegView(c, new String[]{"Przód", "Tył", "Dwa silniki"}, 40, 14);
        motorSeg.setListener(i -> { onMotorsChanged(); recalc(); });
        s.addView(motorSeg, margins(-1, -2, 8));
        TextView hint = T.text(c, "Silnik możesz też dodać lub zdjąć, dotykając koła na rysunku.", 12, T.FAINT, T.REG);
        hint.setPadding(0, dp(10), 0, 0);
        s.addView(hint);
    }

    private void buildBattery() {
        LinearLayout s = section("02", "Bateria", null);
        volts = input(s, "Napięcie", "V", false);
        batA = input(s, "Prąd maks. baterii", "A", true);
        batA.setChips(BAT_A);
        ah = input(s, "Pojemność (do zasięgu)", "Ah", true);
        ah.setChips(AH);
    }

    private void buildMotor() {
        unitSeg = new SegView(c, new String[]{"W", "kW"}, 30, 13);
        unitSeg.setListener(i -> { onUnitChanged(); recalc(); });
        LinearLayout s = section("03", "Silnik i kontroler", unitSeg);
        wFront = input(s, "Moc silnika", "W", false);
        wRear = input(s, "Moc silnika tył", "W", false);
        ctrlA = input(s, "Prąd kontrolera (na silnik)", "A", true);
        wheel = input(s, "Rozmiar koła", "cal", true);
    }

    private void buildLoad() {
        loadSection = section("04", "Obciążenie", null);
        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(14), 0, 0);
        loadSection.addView(top);
        LinearLayout lab = vbox();
        lab.addView(T.text(c, "Twoja waga", 15, T.TXT, T.REG));
        TextView tag = T.text(c, "z wyposażeniem", 11.5f, T.FAINT, T.REG);
        tag.setPadding(0, dp(4), 0, 0);
        lab.addView(tag);
        top.addView(lab, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(stepBtn("−", -1));
        riderVal = T.text(c, "80 kg", 24, T.TXT, T.COND_B);
        riderVal.setGravity(Gravity.CENTER);
        top.addView(riderVal, new LinearLayout.LayoutParams(dp(86), -2));
        top.addView(stepBtn("+", 1));
        rider = new SliderView(c, 30, 180);
        rider.setListener((v, user) -> { riderVal.setText(Math.round(v) + " kg"); schedule(120); });
        loadSection.addView(rider, margins(-1, -2, 8));
        loadSection.addView(rule(), margins(-1, Math.max(1, dp(1)), 8));
        vehMass = input(loadSection, "Waga pojazdu", "kg", true);
    }

    private TextView stepBtn(String s, int delta) {
        TextView b = T.text(c, s, 20, T.TXT, T.COND_B);
        b.setGravity(Gravity.CENTER);
        b.setBackground(T.pressable(c, T.box(c, T.BG2, T.LINE)));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        b.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            rider.setValue(rider.value() + delta);
            riderVal.setText(Math.round(rider.value()) + " kg");
            recalc();
        });
        return b;
    }

    private void buildSticky() {
        sticky = vbox();
        sticky.setBackgroundColor(T.BG2);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(12), dp(20), dp(12));
        stickySpeed = T.text(c, "", 22, T.ACCENT, T.COND_B);
        row.addView(stickySpeed);
        stickyInfo = T.text(c, "", 13.5f, T.SUB, T.COND);
        stickyInfo.setGravity(Gravity.END);
        row.addView(stickyInfo, new LinearLayout.LayoutParams(0, -2, 1));
        sticky.addView(row);
        sticky.addView(rule(), new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        root.addView(sticky, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        sticky.setVisibility(View.INVISIBLE);
        scroll.getViewTreeObserver().addOnScrollChangedListener(this::updateSticky);
    }

    private void updateSticky() {
        boolean show = heroEnd.getTop() - scroll.getScrollY() < 0;
        if (show == stickyShown) return;
        stickyShown = show;
        sticky.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
    }

    // ============================================================ zdarzenia

    private void onVehicleChanged() {
        Physics.Preset p = Physics.PRESETS[vehicle];
        volts.setChips(VOLTS[vehicle]);
        ctrlA.setChips(CTRL[vehicle]);
        wheel.setChips(WHEEL[vehicle]);
        wheel.setHint(T.smart(p.wheelIn));
        vehMass.setChips(MASS[vehicle]);
        vehMass.setHint(T.smart(p.mass));
        setPowerChips();
        updateDiagram();
    }

    private void setPowerChips() {
        boolean kw = unitSeg.selected() == 1;
        double[] src = POWER[vehicle], out = new double[src.length];
        for (int i = 0; i < src.length; i++) out[i] = kw ? src[i] / 1000 : src[i];
        wFront.setChips(out);
        wRear.setChips(out);
        wFront.setUnit(kw ? "kW" : "W");
        wRear.setUnit(kw ? "kW" : "W");
    }

    private void onUnitChanged() {
        boolean kw = unitSeg.selected() == 1;
        for (InputRow r : new InputRow[]{wFront, wRear}) {
            double v = r.value();
            if (v > 0) r.set(T.smart(kw ? v / 1000 : v * 1000), false);
        }
        setPowerChips();
    }

    private void onMotorsChanged() {
        int m = motorSeg.selected();
        boolean dual = m == Physics.DUAL;
        wRear.setVisibility(dual ? View.VISIBLE : View.GONE);
        wFront.setLabel(dual ? "Moc silnika przód" : m == Physics.FRONT ? "Moc silnika (przód)" : "Moc silnika (tył)");
        updateDiagram();
    }

    private void onModeChanged() {
        loadSection.setVisibility(modeSeg.selected() == 0 ? View.GONE : View.VISIBLE);
        updateDiagram();
    }

    private void updateDiagram() {
        vview.set(VEH[vehicle], motorSeg.selected(), modeSeg.selected() == 0);
    }

    private void schedule(long ms) {
        handler.removeCallbacks(recalcLater);
        handler.postDelayed(recalcLater, ms);
    }

    // ============================================================ obliczenia

    private void recalc() {
        if (loading) return;
        handler.removeCallbacks(recalcLater);
        boolean air = modeSeg.selected() == 0, kw = unitSeg.selected() == 1;
        int motors = motorSeg.selected();
        Physics.Input in = new Physics.Input();
        in.p = Physics.PRESETS[vehicle]; in.air = air; in.motors = motors;
        in.volts = volts.value();
        double mul = kw ? 1000 : 1;
        in.wFront = wFront.value() * mul;
        in.wRear = motors == Physics.DUAL ? wRear.value() * mul : motors == Physics.REAR ? in.wFront : 0;
        in.batA = batA.value(); in.ctrlA = ctrlA.value(); in.wheelIn = wheel.value(); in.ah = ah.value();
        in.rider = air ? 0 : rider.value();
        in.vehMass = vehMass.value();
        save();
        show(Physics.compute(in), in);
    }

    private void show(Physics.Result r, Physics.Input in) {
        results.removeAllViews();
        summary.removeAllViews();
        if (r.error != null) {
            gauge.setEmpty("WPISZ DANE");
            heroSub.setText(r.error);
            stickySpeed.setText("");
            stickyInfo.setText(r.error);
            LinearLayout s = resultSection("Brak wyniku", null);
            s.addView(body(r.error + " Wyniki pojawią się od razu po wpisaniu."), margins(-1, -2, 12));
            return;
        }
        double vt = r.vTop * 3.6;
        gauge.set(vt, in.air ? -1 : r.vNl * 3.6, in.air ? "KOŁO W POWIETRZU" : "PRĘDKOŚĆ MAKS.");
        String motorsDesc = in.motors == Physics.DUAL ? "dwa silniki" : in.motors == Physics.FRONT ? "silnik z przodu" : "silnik z tyłu";
        heroSub.setText(SHORT[vehicle] + "  ·  " + motorsDesc + "  ·  " +
                (in.air ? "bez obciążenia" : T.num(r.massTotal, 0) + " kg"));

        double[] acc = pickAccel(r, vt);
        summary.addView(rule(), new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        if (acc != null) spec(summary, "Przyspieszenie 0–" + T.num(acc[0], 0) + " km/h", T.time(acc[1]), null);
        String[] pw = power(r.peElec);
        spec(summary, "Moc szczytowa", pw[0], pw[1]);
        spec(summary, "Moment na kole przy starcie", T.num(r.torqueStart, 0), "Nm");
        if (!in.air) spec(summary, "Koło w powietrzu (szacunek)", T.num(r.vNl * 3.6, 0), "km/h");

        stickySpeed.setText(T.num(vt, 0) + " km/h");
        stickyInfo.setText((acc == null ? "" : "0–" + T.num(acc[0], 0) + " km/h: " + T.time(acc[1]) + "     ") + pw[0] + " " + pw[1]);

        buildAccel(r, in, vt);
        buildDrive(r, in);
        buildRange(r, in);
        buildNotes(r, in);
    }

    private static double[] pickAccel(Physics.Result r, double vt) {
        double[] pref = {100, 50, 45, 25, 20, 10};
        for (double p : pref) {
            if (p > vt * 0.92) continue;
            for (double[] t : r.times) if (t[0] == p) return t;
        }
        return r.times.isEmpty() ? null : r.times.get(r.times.size() - 1);
    }

    private static String[] power(double w) {
        return w >= 1000 ? new String[]{T.num(w / 1000, w >= 10000 ? 1 : 2), "kW"} : new String[]{T.num(w, 0), "W"};
    }

    private void buildAccel(Physics.Result r, Physics.Input in, double vt) {
        LinearLayout s = resultSection("Przyspieszenie",
                in.air ? "Rozpędzanie koła bez obciążenia." : "Na płaskim, ze startu zatrzymanego.");
        double tMax = 0;
        for (double[] t : r.times) tMax = Math.max(tMax, t[1]);
        if (r.times.isEmpty()) s.addView(body("Za mała prędkość maksymalna, żeby pokazać progi."), margins(-1, -2, 12));
        LinearLayout bars = vbox();
        bars.setPadding(0, dp(8), 0, dp(4));
        s.addView(bars);
        for (double[] t : r.times)
            barRow(bars, "0–" + T.num(t[0], 0), "km/h", t[1] / tMax, T.time(t[1]), null);
        s.addView(rule(), margins(-1, Math.max(1, dp(1)), 8));
        if (r.t90 > 0) spec(s, "Do 90% prędkości maks. (" + T.num(vt * 0.9, 0) + " km/h)", T.time(r.t90), null);
        if (r.t100m > 0) spec(s, "100 m ze startu", T.time(r.t100m), null);

        if (chart.getParent() != null) ((ViewGroup) chart.getParent()).removeView(chart);
        chart.setData(r.sT, r.sV, (float) vt, r.times);
        s.addView(chart, margins(-1, dp(230), 18));
        TextView cap = T.text(c, "Prędkość (km/h) w czasie. Przeciągnij palcem po wykresie, żeby odczytać wartość.", 12, T.FAINT, T.REG);
        cap.setPadding(0, dp(10), 0, 0);
        cap.setLineSpacing(dp(2), 1f);
        s.addView(cap);
    }

    private void buildDrive(Physics.Result r, Physics.Input in) {
        LinearLayout s = resultSection("Napęd, moment i siła", null);
        spec(s, "Moment na kole przy starcie", T.num(r.torqueStart, 0), "Nm");
        if (r.motorTorqueStart.length == 2) {
            spec(s, "w tym silnik przedni", T.num(r.motorTorqueStart[0], 0), "Nm");
            spec(s, "w tym silnik tylny", T.num(r.motorTorqueStart[1], 0), "Nm");
        }
        spec(s, "Siła ciągu przy starcie", T.num(r.fStart, 0), "N");
        spec(s, "Moment przy prędkości maks.", T.num(r.torqueTop, 1), "Nm");
        spec(s, "Obroty koła przy prędkości maks.", T.num(r.rpmTop, 0), "obr/min");
        String[] pe = power(r.peElec), pm = power(r.pMech);
        spec(s, "Moc pobierana z baterii", pe[0], pe[1]);
        spec(s, "Moc na kole (sprawność 85%)", pm[0], pm[1]);
        spec(s, "Prąd z baterii", T.num(r.battCurrent, 1), "A");
        if (in.ah > 0) spec(s, "Obciążenie baterii", T.num(r.battCurrent / in.ah, 1), "C");
        spec(s, "Koło", T.smart(r.wheelIn) + "\"", T.num(r.wheelIn * 2.54, 1) + " cm");
        if (r.tractionLimited) note(s, "Start jest ograniczony przyczepnością: przy pełnej mocy koło by buksowało.");
    }

    private void buildRange(Physics.Result r, Physics.Input in) {
        LinearLayout s = resultSection("Szacowany zasięg", "Jazda ze stałą prędkością po płaskim.");
        if (in.air) { s.addView(body("Zasięg liczę w trybie „Z obciążeniem”."), margins(-1, -2, 12)); return; }
        if (in.ah <= 0) {
            s.addView(body("Wpisz pojemność baterii (Ah) w sekcji Bateria, żeby zobaczyć zasięg."), margins(-1, -2, 12));
            return;
        }
        double best = 0;
        for (double[] x : r.range) best = Math.max(best, x[2]);
        spec(s, "Energia użyteczna (90% pojemności)", T.num(r.whUsable, 0), "Wh");
        LinearLayout bars = vbox();
        bars.setPadding(0, dp(10), 0, 0);
        s.addView(bars);
        for (double[] x : r.range)
            barRow(bars, T.num(x[0], 0), "km/h", x[2] / best, T.num(x[2], 0) + " km", T.num(x[1], 1) + " Wh/km");
        TextView n = T.text(c, "W mieście (ruszanie, hamowanie, wiatr) zwykle wychodzi 20–40% mniej.", 12, T.FAINT, T.REG);
        n.setPadding(0, dp(12), 0, 0);
        s.addView(n);
    }

    private void buildNotes(Physics.Result r, Physics.Input in) {
        if (!r.notes.isEmpty() || in.air) {
            LinearLayout s = resultSection("Uwagi", null);
            for (String t : r.notes) note(s, t);
            if (in.air) note(s, "W powietrzu koło rozpędza się prawie natychmiast. Kontroler zwykle łagodzi start, "
                    + "więc w praktyce trwa to około 1–3 s.");
        }
        TextView t = T.text(c, "Wyniki są szacunkiem. Bez KV silnika prędkość liczę z mocy i oporów (powietrze, "
                + "toczenie). Prawdziwe wartości zależą od uzwojenia, ustawień kontrolera, opon i pozycji kierowcy. "
                + "Przyjęta sprawność napędu: 85%.", 12, T.FAINT, T.REG);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(0, dp(30), 0, 0);
        results.addView(t);
    }

    // ============================================================ zapis

    private InputRow[] rows() { return new InputRow[]{volts, batA, ah, wFront, wRear, ctrlA, wheel, vehMass}; }
    private static final String[] KEYS = {"volts", "batA", "ah", "wFront", "wRear", "ctrlA", "wheel", "vehMass"};

    private void save() {
        if (prefs == null) return;
        SharedPreferences.Editor e = prefs.edit();
        e.putInt("vehicle", vehicle);
        e.putInt("mode", modeSeg.selected());
        e.putInt("motor", motorSeg.selected());
        e.putInt("unit", unitSeg.selected());
        e.putFloat("rider", rider.value());
        InputRow[] r = rows();
        for (int i = 0; i < r.length; i++) e.putString(KEYS[i], r[i].get());
        e.putBoolean("init", true);
        e.apply();
    }

    private void load() {
        loading = true;
        boolean has = prefs != null && prefs.getBoolean("init", false);
        vehicle = has ? prefs.getInt("vehicle", 0) : 0;
        vehSeg.select(vehicle, false);
        modeSeg.select(has ? prefs.getInt("mode", 1) : 1, false);
        motorSeg.select(has ? prefs.getInt("motor", 1) : 1, false);
        unitSeg.select(has ? prefs.getInt("unit", 0) : 0, false);
        float rv = has ? prefs.getFloat("rider", 80) : 80;
        rider.setValue(rv);
        riderVal.setText(Math.round(rv) + " kg");
        onVehicleChanged();
        InputRow[] r = rows();
        String[] defaults = {"48", "", "13", "500", "500", "", "", ""};
        for (int i = 0; i < r.length; i++) r[i].set(has ? prefs.getString(KEYS[i], "") : defaults[i], false);
        for (InputRow row : r) row.setListener(typed -> { if (typed) schedule(300); else recalc(); });
        onMotorsChanged();
        onModeChanged();
        loading = false;
    }

    /** Do zrzutów ekranu: ustawia przykładową konfigurację. */
    void demo(int veh, int mode, int motors, String v, String w1, String w2, String ba, String ca, String ahs, float kg) {
        loading = true;
        vehicle = veh;
        vehSeg.select(veh, false);
        modeSeg.select(mode, false);
        motorSeg.select(motors, false);
        onVehicleChanged();
        volts.set(v, false); wFront.set(w1, false); wRear.set(w2, false);
        batA.set(ba, false); ctrlA.set(ca, false); ah.set(ahs, false);
        rider.setValue(kg);
        riderVal.setText(Math.round(kg) + " kg");
        onMotorsChanged();
        onModeChanged();
        loading = false;
        recalc();
    }

    // ============================================================ pomocnicze widoki

    private int dp(float v) { return T.dp(c, v); }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams margins(int w, int h, float topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private View rule() {
        View v = new View(c);
        v.setBackgroundColor(T.LINE);
        return v;
    }

    /** Sekcja wejściowa: numer, tytuł, linia. */
    private LinearLayout section(String n, String title, View right) {
        LinearLayout s = vbox();
        content.addView(s, margins(-1, -2, 40));
        LinearLayout h = new LinearLayout(c);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(0, 0, 0, dp(10));
        h.addView(T.caps(c, n, T.ACCENT));
        TextView t = T.caps(c, title, T.TXT);
        t.setPadding(dp(12), 0, 0, 0);
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (right != null) h.addView(right, new LinearLayout.LayoutParams(dp(96), -2));
        s.addView(h);
        s.addView(rule(), new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        return s;
    }

    private LinearLayout resultSection(String title, String sub) {
        LinearLayout s = vbox();
        results.addView(s, margins(-1, -2, 34));
        s.addView(T.caps(c, title, T.TXT));
        if (sub != null) {
            TextView st = T.text(c, sub, 12.5f, T.SUB, T.REG);
            st.setPadding(0, dp(6), 0, 0);
            s.addView(st);
        }
        s.addView(rule(), margins(-1, Math.max(1, dp(1)), 10));
        return s;
    }

    private InputRow input(LinearLayout parent, String label, String unit, boolean optional) {
        InputRow r = new InputRow(c, label, unit, optional);
        parent.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    /** Wiersz tabeli: etykieta po lewej, wartość po prawej, linia pod spodem. */
    private void spec(LinearLayout parent, String label, String value, String unit) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        TextView l = T.text(c, label, 14.5f, T.SUB, T.REG);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
        SpannableStringBuilder sb = new SpannableStringBuilder();
        span(sb, value, T.TXT, 20, "sans-serif-condensed", true);
        if (unit != null) span(sb, " " + unit, T.SUB, 13.5f, "sans-serif-condensed", false);
        TextView v = T.text(c, sb, 20, T.TXT, T.COND_B);
        v.setGravity(Gravity.END);
        v.setPadding(dp(12), 0, 0, 0);
        row.addView(v);
        parent.addView(row);
        parent.addView(rule(), new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
    }

    /** Wiersz z paskiem: etykieta, pasek, wartość. */
    private void barRow(LinearLayout parent, String label, String unit, double f, String value, String sub) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        LinearLayout l = vbox();
        SpannableStringBuilder sb = new SpannableStringBuilder();
        span(sb, label, T.TXT, 17, "sans-serif-condensed", true);
        span(sb, " " + unit, T.FAINT, 12.5f, "sans-serif-condensed", false);
        l.addView(T.text(c, sb, 17, T.TXT, T.COND_B));
        if (sub != null) {
            TextView st = T.text(c, sub, 11.5f, T.FAINT, T.COND);
            st.setPadding(0, dp(3), 0, 0);
            l.addView(st);
        }
        row.addView(l, new LinearLayout.LayoutParams(dp(96), -2));

        LinearLayout bar = new LinearLayout(c);
        bar.setBackgroundColor(T.TRACK);
        View fill = new View(c);
        fill.setBackgroundColor(T.ACCENT);
        float ff = (float) Math.max(0.02, Math.min(1, f));
        bar.addView(fill, new LinearLayout.LayoutParams(0, -1, ff));
        bar.addView(new View(c), new LinearLayout.LayoutParams(0, -1, 1 - ff));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, dp(6), 1);
        bl.rightMargin = dp(12);
        row.addView(bar, bl);

        TextView v = T.text(c, value, 17, T.TXT, T.COND_B);
        v.setGravity(Gravity.END);
        row.addView(v, new LinearLayout.LayoutParams(dp(64), -2));
        parent.addView(row);
    }

    private void note(LinearLayout parent, String text) {
        LinearLayout n = vbox();
        n.setPadding(0, dp(12), 0, dp(12));
        n.addView(T.caps(c, "Uwaga", T.ACCENT));
        TextView t = T.text(c, text, 14, T.TXT, T.REG);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(0, dp(6), 0, 0);
        n.addView(t);
        parent.addView(n);
        parent.addView(rule(), new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
    }

    private TextView body(String s) {
        TextView t = T.text(c, s, 14, T.SUB, T.REG);
        t.setLineSpacing(dp(3), 1f);
        return t;
    }

    private void span(SpannableStringBuilder sb, String s, int color, float sp, String family, boolean bold) {
        int st = sb.length();
        sb.append(s);
        sb.setSpan(new ForegroundColorSpan(color), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new AbsoluteSizeSpan(Math.round(sp), true), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new TypefaceSpan(family), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold) sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
