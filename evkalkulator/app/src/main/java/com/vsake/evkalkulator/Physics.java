package com.vsake.evkalkulator;

import java.util.ArrayList;
import java.util.List;

/**
 * Prosty model fizyczny pojazdu elektrycznego.
 *
 * Moc: jeśli podano ampery kontrolera, moc szczytowa = V × A (na silnik), w przeciwnym razie
 * moc z tabliczki silnika. Całość ograniczona prądem baterii (jeśli podany).
 * Silnik: stała siła (limit prądu/momentu) do prędkości bazowej, potem stała moc,
 * a przy prędkości "bez obciążenia" siła spada do zera (back-EMF).
 * Bez KV silnika prędkość bez obciążenia jest szacowana z bilansu mocy dla wzorcowego
 * obciążenia (pojazd + 80 kg), dlatego wyniki są przybliżeniem.
 */
public class Physics {
    static final double G = 9.81, RHO = 1.2, ETA = 0.85, MU = 0.9, REF_RIDER = 80;
    static final double INCH = 0.0254;

    public static class Preset {
        final String name; final double cda, crr, wheelIn, mass, rotPerWheel; final int wheels;
        Preset(String n, double cda, double crr, double wheelIn, double mass, double rot, int wheels) {
            this.name = n; this.cda = cda; this.crr = crr; this.wheelIn = wheelIn;
            this.mass = mass; this.rotPerWheel = rot; this.wheels = wheels;
        }
    }

    public static final Preset[] PRESETS = {
            new Preset("Hulajnoga elektryczna", 0.60, 0.015, 10, 20, 2.0, 2),
            new Preset("Rower elektryczny", 0.50, 0.007, 27.5, 25, 1.5, 2),
            new Preset("Skuter / motor elektryczny", 0.60, 0.014, 14, 90, 6.0, 2),
            new Preset("Gokart elektryczny", 0.45, 0.018, 10, 45, 1.5, 4),
    };

    public static final int FRONT = 0, REAR = 1, DUAL = 2;

    public static class Input {
        Preset p; double volts; int motors;
        double wFront, wRear;          // W (0 = brak)
        double batA, ctrlA, wheelIn, ah; // 0 = nie podano
        boolean air; double rider, vehMass;
    }

    public static class Result {
        String error;
        double peElec, pMech, battCurrent, vTop, vNl, vBase;
        double fStart, torqueStart, fTop, torqueTop, rpmTop, wheelIn, massTotal;
        double[] motorTorqueStart;
        boolean tractionLimited;
        List<double[]> times = new ArrayList<>();  // {km/h, s}
        double t100m = -1, t90 = -1;
        float[] sT, sV;                              // próbki do wykresu (s, km/h)
        List<double[]> range = new ArrayList<>();  // {km/h, Wh/km, km}
        double whUsable;
        List<String> notes = new ArrayList<>();
    }

    static double resist(Preset p, double m, double v, boolean air) {
        if (air) return 1.0 + 0.002 * v * v;
        return 0.5 * RHO * p.cda * v * v + p.crr * m * G;
    }

    /** Siła napędowa przy prędkości v (m/s). */
    static double drive(Result r, double fLim, double v) {
        double f = Math.min(fLim, r.pMech / Math.max(v, 0.01));
        double knee = 0.8 * r.vNl;
        if (v > knee) f *= Math.max(0, (r.vNl - v) / (r.vNl - knee));
        return f;
    }

    public static Result compute(Input in) {
        Result r = new Result();
        Preset p = in.p;
        if (in.volts <= 0) { r.error = "Wpisz napięcie baterii (V)."; return r; }
        boolean dual = in.motors == DUAL;
        double w1 = in.motors == REAR ? in.wRear : in.wFront;
        double w2 = dual ? in.wRear : 0;
        if (in.ctrlA <= 0 && (w1 <= 0 || (dual && w2 <= 0))) {
            r.error = dual ? "Wpisz moc obu silników (albo ampery kontrolera)." : "Wpisz moc silnika (albo ampery kontrolera).";
            return r;
        }

        // --- moc ---
        int n = dual ? 2 : 1;
        double[] pe = new double[n];
        double[] rated = dual ? new double[]{w1, w2} : new double[]{w1};
        for (int i = 0; i < n; i++) pe[i] = in.ctrlA > 0 ? in.volts * in.ctrlA : rated[i];
        double peSum = 0; for (double x : pe) peSum += x;
        if (in.batA > 0 && in.volts * in.batA < peSum) {
            double k = in.volts * in.batA / peSum;
            for (int i = 0; i < n; i++) pe[i] *= k;
            r.notes.add("Bateria (" + fmt(in.batA, 0) + " A) ogranicza moc: kontroler" + (dual ? "y chcą" : " chce")
                    + " pobrać " + fmt(peSum / in.volts, 0) + " A.");
            peSum = in.volts * in.batA;
        }
        if (in.ctrlA > 0) {
            for (int i = 0; i < n; i++) if (rated[i] > 0 && pe[i] > rated[i] * 2.5)
                r.notes.add("Kontroler daje " + fmt(pe[i], 0) + " W, czyli ponad 2,5× moc znamionową silnika"
                        + (dual ? (i == 0 ? " przedniego" : " tylnego") : "") + ". Silnik może się przegrzewać.");
        }
        r.peElec = peSum; r.pMech = peSum * ETA; r.battCurrent = peSum / in.volts;

        // --- masy i koło ---
        r.wheelIn = in.wheelIn > 0 ? in.wheelIn : p.wheelIn;
        double rad = r.wheelIn * INCH / 2;
        double veh = in.vehMass > 0 ? in.vehMass : p.mass;
        double rider = in.rider > 0 ? in.rider : 0;
        r.massTotal = veh + rider;

        // --- prędkość bez obciążenia (szacunek z bilansu mocy dla wzorcowej masy) ---
        double mRef = veh + REF_RIDER;
        double lo = 0, hi = 150;
        for (int i = 0; i < 80; i++) {
            double mid = (lo + hi) / 2;
            if (resist(p, mRef, mid, false) * mid < r.pMech) lo = mid; else hi = mid;
        }
        r.vNl = lo * 1.15;
        r.vBase = 0.3 * r.vNl;
        double fLim = r.pMech / r.vBase;
        if (!in.air) {
            double share = dual ? 1.0 : (in.motors == FRONT ? 0.45 : 0.6);
            if (p.wheels == 4 && !dual) share = 0.5;
            double trac = MU * r.massTotal * G * share;
            if (trac < fLim) { fLim = trac; r.tractionLimited = true; }
        }

        // --- prędkość maksymalna: drive(v) = resist(v) ---
        int driven = dual ? 2 : 1;
        if (p.wheels == 4) driven *= 2;
        double mEff = in.air ? p.rotPerWheel * driven : r.massTotal + p.rotPerWheel * p.wheels;
        lo = 0; hi = r.vNl;
        for (int i = 0; i < 80; i++) {
            double mid = (lo + hi) / 2;
            if (drive(r, fLim, mid) > resist(p, r.massTotal, mid, in.air)) lo = mid; else hi = mid;
        }
        r.vTop = lo;

        r.fStart = fLim;
        r.torqueStart = fLim * rad;
        r.motorTorqueStart = new double[n];
        for (int i = 0; i < n; i++) r.motorTorqueStart[i] = r.torqueStart * pe[i] / peSum;
        r.fTop = drive(r, fLim, r.vTop);
        r.torqueTop = r.fTop * rad;
        r.rpmTop = r.vTop / (2 * Math.PI * rad) * 60;

        // --- symulacja przyspieszania ---
        double dt = in.air ? 0.002 : 0.01, t = 0, v = 0, x = 0, tMax = in.air ? 30 : 240;
        double[] marks = marks(r.vTop * 3.6);
        int mi = 0;
        List<float[]> samples = new ArrayList<>();
        samples.add(new float[]{0, 0});
        double target = r.vTop * 0.995;
        while (v < target && t < tMax) {
            double a = (drive(r, fLim, v) - resist(p, r.massTotal, v, in.air)) / mEff;
            if (a <= 0 && v > 0) break;
            v += a * dt; x += v * dt; t += dt;
            while (mi < marks.length && v * 3.6 >= marks[mi]) { r.times.add(new double[]{marks[mi], t}); mi++; }
            if (r.t90 < 0 && v >= 0.9 * r.vTop) r.t90 = t;
            if (r.t100m < 0 && !in.air && x >= 100) r.t100m = t;
            samples.add(new float[]{(float) t, (float) (v * 3.6)});
        }
        // przerzedź próbki do ~300 punktów
        int step = Math.max(1, samples.size() / 300);
        int cnt = (samples.size() + step - 1) / step;
        r.sT = new float[cnt]; r.sV = new float[cnt];
        for (int i = 0, j = 0; i < samples.size() && j < cnt; i += step, j++) {
            r.sT[j] = samples.get(i)[0]; r.sV[j] = samples.get(i)[1];
        }

        // --- zasięg ---
        if (!in.air && in.ah > 0) {
            r.whUsable = in.volts * in.ah * 0.9;
            double vt = r.vTop * 3.6;
            double[] cand = {15, 20, 25, 0.6 * vt, 0.8 * vt, 0.95 * vt};
            java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
            for (double c : cand) if (c <= 0.95 * vt + 0.5 && c >= 5) set.add((int) Math.round(c));
            List<Integer> picked = new ArrayList<>();
            for (int kmh : set) if (picked.isEmpty() || kmh - picked.get(picked.size() - 1) >= 4) picked.add(kmh);
            for (int kmh : picked) {
                double vv = kmh / 3.6;
                double whkm = resist(p, r.massTotal, vv, false) * 1000 / ETA / 3600 + 0.3;
                r.range.add(new double[]{kmh, whkm, r.whUsable / whkm});
            }
        }
        return r;
    }

    static double[] marks(double vTopKmh) {
        List<Double> l = new ArrayList<>();
        double[] base = {10, 20, 25, 30, 40, 45, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150, 160, 180, 200};
        for (double b : base) if (b < vTopKmh * 0.97) l.add(b);
        double[] out = new double[l.size()];
        for (int i = 0; i < out.length; i++) out[i] = l.get(i);
        return out;
    }

    static String fmt(double v, int dec) {
        return String.format(java.util.Locale.US, "%." + dec + "f", v).replace('.', ',');
    }
}
