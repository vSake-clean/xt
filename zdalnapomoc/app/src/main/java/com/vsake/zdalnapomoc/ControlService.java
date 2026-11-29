package com.vsake.zdalnapomoc;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Usługa pierwszoplanowa (foreground) utrzymująca połączenie z ntfy.sh.
 * Nasłuchuje poleceń na temacie "<base>-cmd", wykonuje je przez usługę
 * dostępności i odsyła wyniki na "<base>-res" oraz zrzuty ekranu na "<base>-img".
 *
 * JAWNOŚĆ: dopóki usługa działa, w pasku powiadomień widnieje trwałe
 * powiadomienie informujące, że trwa zdalna sesja; właściciel może ją
 * zatrzymać jednym dotknięciem.
 */
public class ControlService extends Service {

    static final String NTFY = "https://ntfy.sh/";
    static final String CHANNEL = "zdalna_sesja";
    static final int NOTIF_ID = 4201;

    static volatile boolean running = false;
    static volatile String lastEvent = "";

    private volatile boolean alive = false;
    private String base;      // bazowy temat sesji
    private String token;     // token wymagany w poleceniach
    private Thread netThread;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if ("STOP".equals(intent != null ? intent.getAction() : null)) {
            stopEverything();
            return START_NOT_STICKY;
        }
        if (alive) return START_STICKY;

        Store s = new Store(this);
        base = s.base();
        token = s.token();
        if (base == null || base.isEmpty()) { stopSelf(); return START_NOT_STICKY; }

        startForeground(NOTIF_ID, buildNotification("Łączenie z ntfy.sh…"));
        alive = true;
        running = true;
        netThread = new Thread(this::networkLoop, "ntfy-sub");
        netThread.start();
        startHttp();
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onDestroy() {
        stopEverything();
        super.onDestroy();
    }

    private void stopEverything() {
        alive = false;
        running = false;
        if (netThread != null) netThread.interrupt();
        try { if (httpServer != null) httpServer.close(); } catch (Exception ignored) { }
        try { stopForeground(true); } catch (Exception ignored) { }
        stopSelf();
    }

    // ---------- pętla sieciowa (subskrypcja ntfy) ----------

    private void networkLoop() {
        publish(base + "-res", "{\"event\":\"online\"}");
        setEvent("Połączono. Oczekiwanie na polecenia.");
        updateNotification("Sesja aktywna — oczekiwanie na polecenia");
        while (alive) {
            HttpURLConnection c = null;
            try {
                URL u = new URL(NTFY + base + "-cmd/json");
                c = (HttpURLConnection) u.openConnection();
                c.setRequestProperty("Accept", "application/x-ndjson");
                c.setConnectTimeout(15000);
                c.setReadTimeout(0); // stream
                InputStream in = c.getInputStream();
                BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                String line;
                while (alive && (line = br.readLine()) != null) {
                    handleLine(line);
                }
            } catch (Exception e) {
                if (!alive) break;
                setEvent("Rozłączono, ponawiam…");
            } finally {
                if (c != null) try { c.disconnect(); } catch (Exception ignored) { }
            }
            // odczekaj przed ponowieniem
            try { Thread.sleep(3000); } catch (InterruptedException e) { break; }
        }
    }

    private void handleLine(String line) {
        try {
            JSONObject msg = new JSONObject(line);
            String event = msg.optString("event", "");
            if (!"message".equals(event)) return;      // open / keepalive pomijamy
            String body = msg.optString("message", "");
            if (body.isEmpty()) return;
            JSONObject cmd = new JSONObject(body);
            if (!token.equals(cmd.optString("token", ""))) {
                setEvent("Odrzucono polecenie: zły token");
                return;
            }
            dispatch(cmd);
        } catch (Exception ignored) { }
    }

    // ---------- wykonanie poleceń ----------

    private void dispatch(final JSONObject cmd) {
        final String name = cmd.optString("cmd", "");
        setEvent("Polecenie: " + name);
        main.post(() -> run(name, cmd, ntfyOut));
    }

    private void run(String name, JSONObject cmd, Out out) {
        RemoteAccessibilityService acc = RemoteAccessibilityService.get();
        if (acc == null) {
            out.send("{\"ok\":false,\"err\":\"accessibility_off\"}");
            setEvent("Usługa dostępności wyłączona");
            return;
        }
        try {
            switch (name) {
                case "tap":
                    acc.tap((float) cmd.optDouble("x"), (float) cmd.optDouble("y"));
                    out.send(okJson(name, true)); break;
                case "longpress":
                    acc.longPress((float) cmd.optDouble("x"), (float) cmd.optDouble("y"));
                    out.send(okJson(name, true)); break;
                case "swipe":
                    acc.swipe((float) cmd.optDouble("x1"), (float) cmd.optDouble("y1"),
                              (float) cmd.optDouble("x2"), (float) cmd.optDouble("y2"),
                              cmd.optLong("dur", 300));
                    out.send(okJson(name, true)); break;
                case "text":
                    out.send(okJson(name, acc.setText(cmd.optString("value", "")))); break;
                case "enter":
                    out.send(okJson(name, acc.imeEnter())); break;
                case "key":
                    out.send(okJson(name, acc.globalKey(cmd.optString("value", "")))); break;
                case "taptext":
                    out.send(okJson(name, acc.tapByText(cmd.optString("value", "")))); break;
                case "launch":
                    out.send(okJson(name, launch(cmd.optString("pkg", cmd.optString("value", ""))))); break;
                case "apps":
                    out.big(listApps().toString()); break;
                case "dump":
                    out.big(acc.dumpTree().toString()); break;
                case "screenshot":
                    doScreenshot(acc, out); break;
                case "ping":
                    out.send("{\"ok\":true,\"pong\":true}"); break;
                case "done":
                    if (!canOverlay()) { out.send("{\"ok\":false,\"err\":\"overlay_permission\"}"); break; }
                    OverlayManager.get(this).showBanner(
                            cmd.optString("value", "✓ Claude skończył pracować"));
                    setEvent("Pokazano pasek: koniec pracy");
                    out.send(okJson(name, true)); break;
                case "banner":
                    if (!canOverlay()) { out.send("{\"ok\":false,\"err\":\"overlay_permission\"}"); break; }
                    OverlayManager.get(this).showBanner(cmd.optString("value", ""));
                    out.send(okJson(name, true)); break;
                case "show":
                    if (!canOverlay()) { out.send("{\"ok\":false,\"err\":\"overlay_permission\"}"); break; }
                    OverlayManager.get(this).showText(cmd.optString("value", ""),
                            cmd.optInt("secs", 0));
                    out.send(okJson(name, true)); break;
                case "image":
                    if (!canOverlay()) { out.send("{\"ok\":false,\"err\":\"overlay_permission\"}"); break; }
                    showImage(cmd.optString("url", ""), cmd.optInt("secs", 0), out); break;
                case "clearoverlay":
                    OverlayManager.get(this).clearAll(); out.send(okJson(name, true)); break;
                default:
                    out.send("{\"ok\":false,\"err\":\"unknown_cmd\"}");
            }
        } catch (Exception e) {
            out.send("{\"ok\":false,\"err\":\"exception\"}");
        }
    }

    private boolean launch(String q) {
        if (q == null || q.isEmpty()) return false;
        PackageManager pm = getPackageManager();
        Intent i = pm.getLaunchIntentForPackage(q);
        if (i == null) {
            // dopasowanie po nazwie widocznej
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                CharSequence label = ri.loadLabel(pm);
                if (label != null && label.toString().toLowerCase().contains(q.toLowerCase())) {
                    i = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
                    break;
                }
            }
        }
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        return true;
    }

    private JSONArray listApps() {
        JSONArray arr = new JSONArray();
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            try {
                JSONObject o = new JSONObject();
                o.put("label", String.valueOf(ri.loadLabel(pm)));
                o.put("pkg", ri.activityInfo.packageName);
                arr.put(o);
            } catch (Exception ignored) { }
        }
        return arr;
    }

    private void doScreenshot(RemoteAccessibilityService acc, Out out) {
        acc.screenshot(bmp -> {
            if (bmp == null) { out.send("{\"ok\":false,\"err\":\"screenshot_failed\"}"); return; }
            new Thread(() -> {
                try {
                    Bitmap scaled = scale(bmp, 900);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    scaled.compress(Bitmap.CompressFormat.JPEG, 55, bos);
                    byte[] data = bos.toByteArray();
                    out.image(data);
                    setEvent("Wysłano zrzut ekranu");
                } catch (Exception e) {
                    out.send("{\"ok\":false,\"err\":\"screenshot_exc\"}");
                }
            }).start();
        });
    }

    private boolean canOverlay() {
        return android.provider.Settings.canDrawOverlays(this);
    }

    /** Pobiera obraz spod URL i pokazuje go jako nakładkę na środku ekranu. */
    private void showImage(String url, int secs, Out out) {
        if (url == null || url.isEmpty()) { out.send("{\"ok\":false,\"err\":\"no_url\"}"); return; }
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(30000);
                InputStream in = c.getInputStream();
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                byte[] data = bos.toByteArray();
                Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bmp == null) { out.send("{\"ok\":false,\"err\":\"decode_failed\"}"); return; }
                OverlayManager.get(this).showImage(bmp, secs);
                out.send("{\"ok\":true,\"cmd\":\"image\"}");
                setEvent("Pokazano obraz na ekranie");
            } catch (Exception e) {
                out.send("{\"ok\":false,\"err\":\"image_download_failed\"}");
            } finally {
                if (c != null) try { c.disconnect(); } catch (Exception ignored) { }
            }
        }).start();
    }

    private Bitmap scale(Bitmap src, int maxDim) {
        int w = src.getWidth(), h = src.getHeight();
        float f = Math.min(1f, (float) maxDim / Math.max(w, h));
        if (f >= 1f) return src;
        return Bitmap.createScaledBitmap(src, Math.round(w * f), Math.round(h * f), true);
    }

    // ---------- wyjście wyników (ntfy albo odpowiedź HTTP) ----------

    /** Dokąd trafia wynik polecenia: temat ntfy albo odpowiedź na żądanie HTTP. */
    interface Out {
        void send(String json);
        void big(String text);
        void image(byte[] jpg);
    }

    private final Out ntfyOut = new Out() {
        @Override public void send(String json) { reply(json); }
        @Override public void big(String text) { replySmart(base + "-res", text); }
        @Override public void image(byte[] jpg) {
            String url = uploadAttachment(base + "-img", jpg, "ekran.jpg");
            if (url != null) reply("{\"ok\":true,\"cmd\":\"screenshot\",\"url\":\"" + url + "\"}");
            else reply("{\"ok\":false,\"err\":\"upload_failed\"}");
        }
    };

    // ---------- lokalny serwer HTTP (dla tunelu / sieci lokalnej) ----------
    // Nasłuchuje WYŁĄCZNIE na 127.0.0.1:8080. Na zewnątrz wystawia go dopiero
    // tunel uruchomiony przez właściciela (np. cloudflared w Termuxie).
    // POST /cmd  {"token":"..","cmd":"tap",..}            -> wynik w odpowiedzi
    // POST /cmd  {"token":"..","cmds":[{..},{..}]}        -> {"results":[..]} po kolei

    static final int HTTP_PORT = 8080;
    private ServerSocket httpServer;
    private int badAuth = 0;
    private long badAuthSince = 0;

    private void startHttp() {
        new Thread(() -> {
            try {
                httpServer = new ServerSocket(HTTP_PORT, 8, InetAddress.getByName("127.0.0.1"));
                setEvent("Połączono. Lokalny serwer: 127.0.0.1:" + HTTP_PORT);
                while (alive) {
                    final Socket sock = httpServer.accept();
                    new Thread(() -> handleHttp(sock), "http-conn").start();
                }
            } catch (Exception e) {
                if (alive) setEvent("Serwer HTTP niedostępny (port zajęty?)");
            }
        }, "http-srv").start();
    }

    private synchronized boolean authBlocked() {
        long now = System.currentTimeMillis();
        if (now - badAuthSince > 60000) { badAuth = 0; badAuthSince = now; }
        return badAuth >= 10;
    }
    private synchronized void authFailed() { badAuth++; }

    private void handleHttp(Socket sock) {
        try {
            sock.setSoTimeout(15000);
            InputStream in = sock.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String reqLine = br.readLine();
            if (reqLine == null) return;
            int len = 0; String h;
            while ((h = br.readLine()) != null && !h.isEmpty()) {
                if (h.toLowerCase().startsWith("content-length:")) len = Integer.parseInt(h.substring(15).trim());
            }
            if (len > 1_000_000) { httpWrite(sock, 413, "{\"ok\":false,\"err\":\"too_big\"}"); return; }
            char[] cb = new char[len];
            int got = 0;
            while (got < len) { int n = br.read(cb, got, len - got); if (n < 0) break; got += n; }
            String body = new String(cb, 0, got);
            if (!reqLine.startsWith("POST /cmd")) {
                httpWrite(sock, 404, "{\"ok\":false,\"err\":\"not_found\"}"); return;
            }
            if (authBlocked()) { httpWrite(sock, 429, "{\"ok\":false,\"err\":\"too_many_bad_tokens\"}"); return; }
            JSONObject req = new JSONObject(body);
            if (!token.equals(req.optString("token", ""))) {
                authFailed();
                setEvent("Odrzucono żądanie HTTP: zły token");
                httpWrite(sock, 401, "{\"ok\":false,\"err\":\"bad_token\"}"); return;
            }
            JSONArray list = req.optJSONArray("cmds");
            if (list == null) {
                httpWrite(sock, 200, runSync(req)); return;
            }
            JSONArray results = new JSONArray();
            for (int i = 0; i < list.length() && alive; i++) {
                String res = runSync(list.getJSONObject(i));
                try { results.put(new JSONObject(res)); } catch (Exception e) { results.put(res); }
            }
            httpWrite(sock, 200, new JSONObject().put("results", results).toString());
        } catch (Exception e) {
            try { httpWrite(sock, 400, "{\"ok\":false,\"err\":\"bad_request\"}"); } catch (Exception ignored) { }
        } finally {
            try { sock.close(); } catch (Exception ignored) { }
        }
    }

    /** Wykonuje jedno polecenie i czeka na jego wynik (maks. 25 s). */
    private String runSync(JSONObject cmd) {
        final String name = cmd.optString("cmd", "");
        final CompletableFuture<String> fut = new CompletableFuture<>();
        setEvent("Polecenie (HTTP): " + name);
        Out out = new Out() {
            @Override public void send(String json) { fut.complete(json); }
            @Override public void big(String text) { fut.complete(text); }
            @Override public void image(byte[] jpg) {
                fut.complete("{\"ok\":true,\"cmd\":\"screenshot\",\"jpg_b64\":\""
                        + android.util.Base64.encodeToString(jpg, android.util.Base64.NO_WRAP) + "\"}");
            }
        };
        main.post(() -> run(name, cmd, out));
        try { return fut.get(25, TimeUnit.SECONDS); }
        catch (Exception e) { return "{\"ok\":false,\"err\":\"timeout\"}"; }
    }

    private void httpWrite(Socket sock, int code, String json) throws Exception {
        byte[] b = json.getBytes("UTF-8");
        String head = "HTTP/1.1 " + code + " X\r\nContent-Type: application/json; charset=utf-8\r\n"
                + "Content-Length: " + b.length + "\r\nConnection: close\r\n\r\n";
        OutputStream os = sock.getOutputStream();
        os.write(head.getBytes("UTF-8")); os.write(b); os.flush();
    }

    // ---------- publikowanie wyników ----------

    private void replyOk(String name) { reply("{\"ok\":true,\"cmd\":\"" + name + "\"}"); }
    private String okJson(String name, boolean ok) {
        return "{\"ok\":" + ok + ",\"cmd\":\"" + name + "\"}";
    }
    private void reply(String json) { new Thread(() -> publish(base + "-res", json)).start(); }

    /** Mały wynik publikuje jako tekst; duży wysyła jako załącznik. */
    private void replySmart(String topic, String text) {
        new Thread(() -> {
            try {
                if (text.length() <= 3500) {
                    publish(topic, text);
                } else {
                    String url = uploadAttachment(topic, text.getBytes("UTF-8"), "wynik.json");
                    publish(topic, "{\"ok\":true,\"big\":true,\"url\":\"" + url + "\"}");
                }
            } catch (Exception ignored) { }
        }).start();
    }

    private void publish(String topic, String body) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(NTFY + topic);
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            byte[] data = body.getBytes("UTF-8");
            OutputStream os = c.getOutputStream();
            os.write(data); os.flush(); os.close();
            c.getResponseCode();
        } catch (Exception ignored) {
        } finally {
            if (c != null) try { c.disconnect(); } catch (Exception ignored) { }
        }
    }

    /** Wysyła plik jako załącznik ntfy i zwraca jego adres URL. */
    private String uploadAttachment(String topic, byte[] data, String filename) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(NTFY + topic);
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod("PUT");
            c.setDoOutput(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Filename", filename);
            OutputStream os = c.getOutputStream();
            os.write(data); os.flush(); os.close();
            InputStream in = c.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = br.readLine()) != null) sb.append(l);
            JSONObject resp = new JSONObject(sb.toString());
            JSONObject att = resp.optJSONObject("attachment");
            return att != null ? att.optString("url", null) : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) try { c.disconnect(); } catch (Exception ignored) { }
        }
    }

    // ---------- powiadomienie / stan ----------

    private void setEvent(String txt) {
        lastEvent = txt;
        updateNotification(txt);
    }

    private Notification buildNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "Zdalna sesja", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Informuje, że trwa jawna zdalna sesja pomocy.");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pOpen = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent stop = new Intent(this, ControlService.class).setAction("STOP");
        PendingIntent pStop = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL)
                .setContentTitle("● Trwa zdalna sesja pomocy")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .setContentIntent(pOpen)
                .addAction(new Notification.Action.Builder(
                        null, "ZATRZYMAJ SESJĘ", pStop).build())
                .build();
    }

    private void updateNotification(String text) {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.notify(NOTIF_ID, buildNotification(text));
        } catch (Exception ignored) { }
    }
}
