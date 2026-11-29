package com.xt.wiadomosci;

/**
 * Tekst JSON wysyłany do aplikacji na zegarku (bez zależności od Androida,
 * więc da się go przetestować zwykłą Javą). Format:
 * {"v":1,"id":"…","p":"com.whatsapp","a":"WhatsApp","t":"Mama","m":"Hej","ts":1764450000000}
 */
public final class Payload {
    static final int MAX_TITLE = 60;
    static final int MAX_APP = 30;
    static final int MAX_TEXT = 500;

    private Payload() {}

    public static String build(String id, String pkg, String app, String title, String text, long ts) {
        StringBuilder b = new StringBuilder(64 + (text == null ? 0 : text.length()));
        b.append("{\"v\":1");
        field(b, "id", id, 80);
        field(b, "p", pkg, 120);
        field(b, "a", app, MAX_APP);
        field(b, "t", title, MAX_TITLE);
        field(b, "m", text, MAX_TEXT);
        b.append(",\"ts\":").append(ts).append('}');
        return b.toString();
    }

    private static void field(StringBuilder b, String key, String value, int max) {
        b.append(",\"").append(key).append("\":\"");
        escape(b, cut(value == null ? "" : value, max));
        b.append('"');
    }

    /** Skraca tekst, nie rozcinając par znaków (emoji). */
    static String cut(String s, int max) {
        if (s.length() <= max) return s;
        int end = max - 1;
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end) + "…";
    }

    static void escape(StringBuilder b, String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': break;
                case '\t': b.append(' '); break;
                default:
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
            }
        }
    }

    /** Krótki identyfikator wiadomości (powtórki mają ten sam). */
    public static String id(String pkg, String title, String text, long ts) {
        int h = (pkg + "|" + title + "|" + text).hashCode();
        return Long.toString(ts / 1000, 36) + Integer.toHexString(h);
    }
}
