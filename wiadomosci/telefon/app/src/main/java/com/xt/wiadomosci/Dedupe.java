package com.xt.wiadomosci;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pomija powtórki: komunikatory często wysyłają to samo powiadomienie
 * kilka razy (aktualizacja rozmowy, dźwięk, odczyt). Ten sam tekst z tej
 * samej aplikacji w ciągu {@code windowMs} przechodzi tylko raz.
 */
public final class Dedupe {
    private final long windowMs;
    private final int max;
    private final LinkedHashMap<String, Long> seen = new LinkedHashMap<>();

    public Dedupe(long windowMs, int max) {
        this.windowMs = windowMs;
        this.max = max;
    }

    public synchronized boolean fresh(String key, long now) {
        Iterator<Map.Entry<String, Long>> it = seen.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > windowMs) it.remove();
        }
        if (seen.containsKey(key)) return false;
        seen.put(key, now);
        while (seen.size() > max) {
            it = seen.entrySet().iterator();
            it.next();
            it.remove();
        }
        return true;
    }
}
