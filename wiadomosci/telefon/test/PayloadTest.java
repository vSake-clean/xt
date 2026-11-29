import com.xt.wiadomosci.Dedupe;
import com.xt.wiadomosci.Payload;

/** Test bez Androida: javac + java (zobacz README). */
public class PayloadTest {
    static int n = 0;
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        n++;
    }
    public static void main(String[] a) {
        String j = Payload.build("x1", "com.whatsapp", "WhatsApp", "Mama \"Ola\"", "Linia 1\nLinia 2\\ ok 👍 zażółć", 1764450000000L);
        check(j.equals("{\"v\":1,\"id\":\"x1\",\"p\":\"com.whatsapp\",\"a\":\"WhatsApp\",\"t\":\"Mama \\\"Ola\\\"\",\"m\":\"Linia 1\\nLinia 2\\\\ ok 👍 zażółć\",\"ts\":1764450000000}"), "json: " + j);
        String longText = "a".repeat(499) + "😀";
        String cut = Payload.build("i", "p", "A", "T", longText, 1);
        check(!cut.contains("\uD83D\"") && cut.contains("…"), "cięcie nie rozcina emoji: " + cut.substring(cut.length() - 20));
        check(Payload.build("i", null, null, null, "\u0001x", 5).contains("\\u0001x"), "znaki sterujące");
        check(Payload.id("p", "t", "m", 1000).equals(Payload.id("p", "t", "m", 1000)), "id stałe");
        String withPrev = Payload.withPrev("{\"v\":1,\"id\":\"c\"}", java.util.Arrays.asList("{\"id\":\"b\"}", "{\"id\":\"a\"}"));
        check(withPrev.equals("{\"v\":1,\"id\":\"c\",\"prev\":[{\"id\":\"b\"},{\"id\":\"a\"}]}"), "prev: " + withPrev);
        check(Payload.withPrev("{\"id\":\"c\"}", new java.util.ArrayList<>()).equals("{\"id\":\"c\"}"), "bez prev");
        Dedupe d = new Dedupe(120000, 3);
        check(d.fresh("a", 0), "pierwsze przechodzi");
        check(!d.fresh("a", 1000), "powtórka odrzucona");
        check(d.fresh("a", 200000), "po czasie znowu");
        d.fresh("b", 200001); d.fresh("c", 200002); d.fresh("e", 200003);
        check(d.fresh("a", 200004), "limit wypycha najstarsze");
        System.out.println("OK: " + n + " testów Javy");
        System.out.println(j);
    }
}
