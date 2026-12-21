package com.vsake.evkalkulator;

import android.graphics.Path;
import android.graphics.RectF;

/** Rysunki pojazdów z boku (siatka 24×24), używane na schemacie napędu. */
final class Icons {
    private Icons() {}

    static final int SCOOTER = 0, BIKE = 1, MOTO = 2, KART = 3;

    static final class Vehicle {
        final Path body = new Path();
        /** Koła: {x, y, r}: tył, potem przód. Przód pojazdu jest po prawej. */
        float[][] wheels;
    }

    private static final Vehicle[] CACHE = new Vehicle[4];

    static Vehicle get(int type) {
        if (CACHE[type] == null) CACHE[type] = build(type);
        return CACHE[type];
    }

    private static void line(Path p, float x1, float y1, float x2, float y2) { p.moveTo(x1, y1); p.lineTo(x2, y2); }

    private static void poly(Path p, float... xy) {
        p.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
    }

    private static Vehicle build(int type) {
        Vehicle v = new Vehicle();
        Path s = v.body;
        switch (type) {
            case SCOOTER:
                v.wheels = new float[][]{{5f, 17.5f, 2.6f}, {19f, 17.5f, 2.6f}};
                poly(s, 5f, 17.5f, 7.3f, 14.8f, 17f, 14.8f);
                line(s, 19f, 17.5f, 16.2f, 4.6f);
                line(s, 14.2f, 4.6f, 18f, 4.6f);
                break;
            case BIKE:
                v.wheels = new float[][]{{5.5f, 16.5f, 3.6f}, {18.5f, 16.5f, 3.6f}};
                poly(s, 5.5f, 16.5f, 11f, 16.5f, 15.8f, 9.5f, 9.6f, 9.5f, 5.5f, 16.5f);
                line(s, 11f, 16.5f, 9.1f, 7.7f);
                line(s, 7.6f, 7.7f, 10.6f, 7.7f);
                line(s, 18.5f, 16.5f, 15.4f, 7.2f);
                line(s, 15.4f, 7.2f, 17.4f, 6.6f);
                break;
            case MOTO:
                v.wheels = new float[][]{{5f, 17f, 3.2f}, {19f, 17f, 3.2f}};
                poly(s, 5f, 17f, 8f, 12f, 11.5f, 12f, 13f, 10.4f, 16.6f, 10.4f);
                line(s, 19f, 17f, 16.2f, 7.4f);
                line(s, 15f, 7.4f, 17.8f, 6.9f);
                s.addRect(new RectF(9f, 13.5f, 13.6f, 16.6f), Path.Direction.CW);
                break;
            default:
                v.wheels = new float[][]{{5.5f, 18f, 2.6f}, {18.5f, 18f, 2.6f}};
                line(s, 2.5f, 15.6f, 21.6f, 15.6f);
                poly(s, 15f, 15.6f, 16.4f, 13.1f, 21f, 13.1f, 21.6f, 15.6f);
                line(s, 8.6f, 15.6f, 7.6f, 10.4f);
                s.addCircle(10.2f, 8f, 1.9f, Path.Direction.CW);
                line(s, 15.4f, 13.1f, 13.4f, 10.4f);
                line(s, 12.3f, 9.5f, 14.4f, 11.3f);
        }
        return v;
    }
}
