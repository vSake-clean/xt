package com.vsake.tiktokneo;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.RenderProcessGoneDetail;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Główny ekran: prawdziwy TikTok (strona mobilna tiktok.com) w WebView,
 * z filtrem reklam wstrzykiwanym na starcie każdej strony.
 */
public class MainActivity extends Activity {
    static final String HOME = "https://www.tiktok.com/foryou";

    /** Strony TikToka, które zostają w aplikacji. Reszta otwiera się w przeglądarce. */
    private static final String[] INTERNAL = {
            "tiktok.com", "tiktok.eu", "tiktokv.com", "tiktokv.eu", "tiktokv.us",
            "tiktokw.eu", "tiktokw.us", "tiktokcdn.com", "tiktokcdn-eu.com", "tiktokcdn-us.com",
            "byteoversea.com", "ibytedtos.com", "ibyteimg.com", "ttwstatic.com", "musical.ly",
            "tiktokglobalshop.com"
    };
    /** Skrypt i mostek działają tylko na tych originach. */
    private static final Set<String> ORIGINS = new HashSet<>(Arrays.asList(
            "https://*.tiktok.com", "https://tiktok.com"));

    private static final int REQ_FILE = 1;

    private FrameLayout root;
    private WebView web;
    private ProgressBar progress;
    private View errorView;
    private View customView;
    private ImageView fab;
    private WebChromeClient.CustomViewCallback customCallback;
    private ValueCallback<Uri[]> fileCallback;

    private ScriptHandler scriptHandler;
    private String script = "";
    private boolean docStartSupported;
    private String webViewUa;
    private String browserUa;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        root.addView(progress, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        setContentView(root);
        setupFab();

        setupWebView();
        installBridge();
        installScript();

        if (state != null && web.restoreState(state) != null) return;
        web.loadUrl(urlFrom(getIntent()));
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);

        // Strona dostaje zwykły identyfikator mobilnego Chrome (bez znacznika WebView),
        // żeby pokazywała pełną wersję mobilną, a nie zachętę do aplikacji.
        webViewUa = s.getUserAgentString();
        browserUa = webViewUa.replace("; wv)", ")").replaceAll("Version/\\d+(\\.\\d+)* ", "");
        s.setUserAgentString(browserUa);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener((url, ua, disposition, mime, length) -> download(url, ua, disposition, mime));
    }

    /** Mostek strona -> aplikacja: "settings" (otwórz ustawienia), "ads:N" (licznik reklam). */
    private void installBridge() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return;
        WebViewCompat.addWebMessageListener(web, "NeoBridge", ORIGINS,
                (view, message, origin, isMainFrame, reply) -> {
                    String data = message.getData();
                    if (data == null) return;
                    if (data.equals("settings")) {
                        openPremium();
                    } else if (data.startsWith("ads:")) {
                        try {
                            Prefs.addBlocked(this, Long.parseLong(data.substring(4)));
                        } catch (NumberFormatException ignored) {
                            // zła wiadomość: pomiń
                        }
                    }
                });
    }

    /** Rejestruje skrypt na start dokumentu. Zwraca true, gdy konfiguracja się zmieniła. */
    private boolean installScript() {
        String js = Prefs.script(this);
        if (js.equals(script)) return false;
        script = js;
        if (scriptHandler != null) {
            scriptHandler.remove();
            scriptHandler = null;
        }
        docStartSupported = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
        if (docStartSupported && !js.isEmpty()) {
            scriptHandler = WebViewCompat.addDocumentStartJavaScript(web, js, ORIGINS);
        }
        return true;
    }

    private String urlFrom(Intent intent) {
        Uri data = intent != null ? intent.getData() : null;
        if (data != null && isInternal(data.getHost())) return data.toString();
        return HOME;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getData() != null) web.loadUrl(urlFrom(intent));
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        fab.setVisibility(Prefs.showFab(this) && customView == null ? View.VISIBLE : View.GONE);
        root.post(this::placeFab);
        boolean changed = installScript();
        if (Prefs.takeReload(this)) {
            web.clearHistory();
            web.loadUrl(HOME);
        } else if (changed) {
            web.reload();
        }
    }

    @Override
    protected void onPause() {
        web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        root.removeAllViews();
        web.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideCustomView();
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    // ---------------------------------------------------------------- nawigacja

    static boolean isInternal(String host) {
        if (host == null) return false;
        host = host.toLowerCase();
        for (String d : INTERNAL) {
            if (host.equals(d) || host.endsWith("." + d)) return true;
        }
        return false;
    }

    private static boolean isGoogleAccounts(String host) {
        return host != null && host.toLowerCase().equals("accounts.google.com");
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Brak aplikacji do otwarcia linku", Toast.LENGTH_SHORT).show();
        }
    }

    private class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            Uri uri = req.getUrl();
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            String url = uri.toString();

            if (scheme.equals("http") || scheme.equals("https")) {
                String host = uri.getHost();
                // Google nie pozwala logować się w osadzonych przeglądarkach: tam
                // pokazujemy prawdziwy identyfikator WebView i decyzję zostawiamy Google.
                String ua = isGoogleAccounts(host) ? webViewUa : browserUa;
                if (req.isForMainFrame() && !ua.equals(view.getSettings().getUserAgentString())) {
                    view.getSettings().setUserAgentString(ua);
                    view.loadUrl(url);
                    return true;
                }
                if (!req.isForMainFrame() || isInternal(host) || isGoogleAccounts(host)) return false;
                openExternal(uri);
                return true;
            }
            if (scheme.equals("intent")) {
                // "Otwórz w aplikacji TikTok" - zostajemy tutaj; ewentualnie strona zastępcza.
                try {
                    Intent i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                    String fallback = i.getStringExtra("browser_fallback_url");
                    if (fallback != null && isInternal(Uri.parse(fallback).getHost())) view.loadUrl(fallback);
                } catch (Exception ignored) {
                    // zły link intent: pomiń
                }
                return true;
            }
            if (scheme.equals("mailto") || scheme.equals("tel") || scheme.equals("sms")) {
                openExternal(uri);
                return true;
            }
            // snssdk..., tiktok://, market:// itd. - nie wychodzimy z aplikacji.
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            hideError();
            // Starszy WebView bez skryptów na start dokumentu: wstrzyknij jak najwcześniej.
            if (!docStartSupported && isInternal(Uri.parse(url).getHost())) {
                view.evaluateJavascript(script, null);
            }
        }

        @Override
        public void onPageCommitVisible(WebView view, String url) {
            if (!docStartSupported && isInternal(Uri.parse(url).getHost())) {
                view.evaluateJavascript(script, null);
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
            if (req.isForMainFrame()) showError(String.valueOf(err.getDescription()));
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // Proces strony padł: odbuduj ekran zamiast zamykać aplikację.
            recreate();
            return true;
        }
    }

    // ---------------------------------------------------------------- WebChromeClient

    private class Chrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView view, int p) {
            progress.setProgress(p);
            progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = cb;
            try {
                startActivityForResult(params.createIntent(), REQ_FILE);
            } catch (ActivityNotFoundException e) {
                fileCallback = null;
                return false;
            }
            return true;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (customView != null) {
                callback.onCustomViewHidden();
                return;
            }
            customView = view;
            customCallback = callback;
            view.setBackgroundColor(Color.BLACK);
            root.addView(view, new FrameLayout.LayoutParams(-1, -1));
            web.setVisibility(View.GONE);
            fab.setVisibility(View.GONE);
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        }

        @Override
        public void onHideCustomView() {
            hideCustomView();
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            request.deny();
        }
    }

    private void hideCustomView() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        web.setVisibility(View.VISIBLE);
        if (Prefs.showFab(this)) fab.setVisibility(View.VISIBLE);
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // ---------------------------------------------------------------- pobieranie

    private void download(String url, String ua, String disposition, String mime) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            Toast.makeText(this, "Tego pliku nie da się pobrać", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            String name = URLUtil.guessFileName(url, disposition, mime);
            r.setMimeType(mime);
            r.addRequestHeader("User-Agent", ua);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) r.addRequestHeader("Cookie", cookies);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            Toast.makeText(this, "Pobieram: " + name, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Pobieranie nie powiodło się", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------------------------------------------------------- ekran błędu

    private void showError(String why) {
        if (errorView == null) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackgroundColor(Color.BLACK);
            box.setPadding(dp(32), dp(32), dp(32), dp(32));
            TextView t = new TextView(this);
            t.setTag("msg");
            t.setTextColor(Color.WHITE);
            t.setTextSize(17);
            t.setGravity(Gravity.CENTER);
            box.addView(t);
            Button retry = new Button(this);
            retry.setText("Spróbuj ponownie");
            retry.setAllCaps(false);
            retry.setOnClickListener(v -> {
                hideError();
                web.reload();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = dp(20);
            box.addView(retry, lp);
            errorView = box;
            root.addView(errorView, new FrameLayout.LayoutParams(-1, -1));
        }
        ((TextView) errorView.findViewWithTag("msg")).setText("Brak połączenia z TikTokiem.\n\n" + why);
        errorView.setVisibility(View.VISIBLE);
    }

    private void hideError() {
        if (errorView != null) errorView.setVisibility(View.GONE);
    }

    // ---------------------------------------------------------------- przycisk Premium

    private void openPremium() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    /** Okrągły przycisk z koroną nad TikTokiem: dotknij = menu Premium, przeciągnij = przesuń. */
    private void setupFab() {
        fab = new ImageView(this);
        fab.setImageResource(R.drawable.ic_crown);
        int pad = dp(11);
        fab.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF7C3AFF, 0xFFD633FF});
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(dp(1), 0x66FFFFFF);
        fab.setBackground(bg);
        fab.setAlpha(FAB_ALPHA);
        fab.setElevation(dp(6));
        fab.setContentDescription(Prefs.MENU_LABEL);
        fab.setOnClickListener(v -> openPremium());
        fab.setOnTouchListener(new FabTouch());
        root.addView(fab, new FrameLayout.LayoutParams(dp(46), dp(46)));
        fab.setVisibility(Prefs.showFab(this) ? View.VISIBLE : View.GONE);
        root.post(this::placeFab);
    }

    private static final float FAB_ALPHA = 0.85f;

    /** Ustawia przycisk przy zapisanej krawędzi i wysokości. */
    private void placeFab() {
        if (fab == null || root.getWidth() == 0) return;
        int margin = dp(8);
        int maxX = root.getWidth() - fab.getWidth() - margin;
        int maxY = root.getHeight() - fab.getHeight() - margin;
        fab.setX(Prefs.fabSide(this) == 0 ? margin : Math.max(margin, maxX));
        fab.setY(clamp(Prefs.fabY(this) * root.getHeight(), margin, Math.max(margin, maxY)));
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        root.post(this::placeFab);
    }

    private class FabTouch implements View.OnTouchListener {
        private float downX, downY, startX, startY;
        private boolean dragging;
        private final int slop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = v.getX();
                    startY = v.getY();
                    dragging = false;
                    v.setAlpha(1f);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragging && Math.hypot(dx, dy) > slop) dragging = true;
                    if (dragging) {
                        v.setX(clamp(startX + dx, 0, root.getWidth() - v.getWidth()));
                        v.setY(clamp(startY + dy, 0, root.getHeight() - v.getHeight()));
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setAlpha(FAB_ALPHA);
                    if (dragging) {
                        // Przyklej do bliższej krawędzi i zapamiętaj miejsce.
                        int side = v.getX() + v.getWidth() / 2f < root.getWidth() / 2f ? 0 : 1;
                        Prefs.setFabPos(MainActivity.this, side, v.getY() / Math.max(1, root.getHeight()));
                        placeFab();
                    } else {
                        v.performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setAlpha(FAB_ALPHA);
                    if (dragging) placeFab();
                    return true;
                default:
                    return false;
            }
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
