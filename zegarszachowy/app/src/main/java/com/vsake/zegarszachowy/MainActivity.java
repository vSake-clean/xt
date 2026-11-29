package com.vsake.zegarszachowy;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    static final int REQ_SETTINGS = 1;
    static final int C_IDLE = 0xFF37474F, C_ACTIVE = 0xFF2E7D32, C_PAUSED = 0xFFF9A825,
            C_FLAG = 0xFFB71C1C, C_LOW = 0xFFE65100, C_BAR = 0xFF0B0F12;

    private SharedPreferences prefs;
    private ChessClock clock;
    private final Panel[] panels = new Panel[2];   // 0 = góra (obrócona), 1 = dół
    private Button btnPause, btnSound, btnEdit;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ToneGenerator tone;
    private Vibrator vibrator;
    private boolean sound, vibrate;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            if (clock.tick(now)) onFlag();
            refresh();
            if (clock.running()) handler.postDelayed(this, 50);
        }
    };

    /** Pasek pozostałego czasu. */
    static class Progress extends View {
        float value = 1f;
        int color = Color.WHITE;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Progress(Context c) { super(c); }
        void set(float v, int c) {
            v = Math.max(0f, Math.min(1f, v));
            if (Math.abs(v - value) > 0.001f || c != color) { value = v; color = c; invalidate(); }
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float h = getHeight(), r = h / 2f;
            paint.setColor(0x33FFFFFF);
            cv.drawRoundRect(new android.graphics.RectF(0, 0, getWidth(), h), r, r, paint);
            paint.setColor(color);
            cv.drawRoundRect(new android.graphics.RectF(0, 0, Math.max(h, getWidth() * value), h), r, r, paint);
        }
    }

    class Panel {
        final int player;
        final FrameLayout root;
        final TextView name, status, time, caption, hint;
        final TextView[] statVal = new TextView[3], statCap = new TextView[3];
        final LinearLayout stats;
        final Progress progress;
        final GradientDrawable bg = new GradientDrawable();
        ObjectAnimator pulse;
        String lastText = "", lastStatus = "";
        int lastBg = 0;

        Panel(Context ctx, int player) {
            this.player = player;
            root = new FrameLayout(ctx);
            bg.setCornerRadius(dp(22));
            bg.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            root.setBackground(bg);
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(18), dp(14), dp(18), dp(14));

            LinearLayout head = new LinearLayout(ctx);
            head.setGravity(Gravity.CENTER_VERTICAL);
            name = text(ctx, 22, true);
            name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            status = text(ctx, 14, true);
            status.setPadding(dp(12), dp(5), dp(12), dp(5));
            GradientDrawable chip = new GradientDrawable();
            chip.setCornerRadius(dp(30));
            chip.setColor(0x40000000);
            status.setBackground(chip);
            status.setLetterSpacing(0.08f);
            head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            head.addView(status, new LinearLayout.LayoutParams(-2, -2));
            col.addView(head, wrap());

            col.addView(new View(ctx), new LinearLayout.LayoutParams(-1, 0, 1f));
            time = new TextView(ctx);
            time.setGravity(Gravity.CENTER);
            time.setTextColor(Color.WHITE);
            time.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            time.setIncludeFontPadding(false);
            time.setFontFeatureSettings("tnum");
            time.setShadowLayer(dp(6), 0, dp(2), 0x55000000);
            col.addView(time, wrap());
            caption = text(ctx, 13, false);
            caption.setLetterSpacing(0.15f);
            col.addView(caption, wrap());
            progress = new Progress(ctx);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(8));
            pl.setMargins(dp(10), dp(10), dp(10), 0);
            col.addView(progress, pl);
            hint = text(ctx, 16, false);
            hint.setPadding(0, dp(10), 0, 0);
            col.addView(hint, wrap());
            col.addView(new View(ctx), new LinearLayout.LayoutParams(-1, 0, 1f));

            stats = new LinearLayout(ctx);
            for (int i = 0; i < 3; i++) {
                LinearLayout c = new LinearLayout(ctx);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setGravity(Gravity.CENTER);
                statVal[i] = text(ctx, 20, true);
                statCap[i] = text(ctx, 10, false);
                statCap[i].setLetterSpacing(0.1f);
                c.addView(statVal[i]);
                c.addView(statCap[i]);
                GradientDrawable cb = new GradientDrawable();
                cb.setCornerRadius(dp(12));
                cb.setColor(0x26000000);
                c.setBackground(cb);
                c.setPadding(0, dp(6), 0, dp(6));
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
                sl.setMargins(dp(3), 0, dp(3), 0);
                stats.addView(c, sl);
            }
            col.addView(stats, wrap());

            root.addView(col, new FrameLayout.LayoutParams(-1, -1));
            root.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View v, MotionEvent e) {
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) onPress(Panel.this.player);
                    return true;
                }
            });
            if (player == 0) root.setRotation(180f);
        }

        void setBg(int top, int bottom) {
            if (lastBg == top) return;
            lastBg = top;
            bg.setColors(new int[]{top, bottom});
        }

        void setStatus(String s, boolean blink) {
            if (s.equals(lastStatus)) return;
            lastStatus = s;
            status.setText(s);
            status.setVisibility(s.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            if (pulse != null) { pulse.cancel(); pulse = null; }
            status.setAlpha(1f);
            if (blink) {
                pulse = ObjectAnimator.ofFloat(status, "alpha", 1f, 0.35f);
                pulse.setDuration(650);
                pulse.setRepeatMode(ValueAnimator.REVERSE);
                pulse.setRepeatCount(ValueAnimator.INFINITE);
                pulse.start();
            }
        }

        void stat(int i, String val, String cap) {
            statVal[i].setText(val);
            statCap[i].setText(cap);
        }

        void bounce() {
            root.animate().scaleX(0.96f).scaleY(0.96f).setDuration(60).withEndAction(new Runnable() {
                @Override public void run() { root.animate().scaleX(1f).scaleY(1f).setDuration(120).start(); }
            }).start();
        }

        void setTime(String s, int color) {
            time.setTextColor(color);
            if (s.length() != lastText.length()) fit(s);
            if (!s.equals(lastText)) time.setText(s);
            lastText = s;
        }

        void fit(String s) {
            int w = root.getWidth() - dp(36), h = root.getHeight();
            if (w <= 0 || h == 0) { lastText = ""; return; }
            Paint p = new Paint();
            p.setTypeface(time.getTypeface());
            p.setTextSize(100);
            p.setFontFeatureSettings("tnum");
            float byW = (w * 0.95f) / p.measureText(s) * 100f;
            float byH = h * 0.36f;
            time.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.min(byW, byH));
        }
    }

    private static TextView text(Context ctx, int sp, boolean bold) {
        TextView t = new TextView(ctx);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("clock", MODE_PRIVATE);
        sound = prefs.getBoolean("sound", true);
        vibrate = prefs.getBoolean("vibrate", true);
        clock = new ChessClock(TimeControl.load(prefs));
        clock.load(prefs, SystemClock.elapsedRealtime());
        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        try { tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 70); } catch (RuntimeException ignored) { }

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setBackgroundColor(C_BAR);
        panels[0] = new Panel(this, 0);
        panels[1] = new Panel(this, 1);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(C_BAR);
        btnPause = barButton(bar, "⏸", "Pauza");
        Button btnReset = barButton(bar, "↺", "Nowa");
        btnEdit = barButton(bar, "±", "Korekta");
        Button btnSet = barButton(bar, "⚙", "Tempo");
        btnSound = barButton(bar, "🔊", "Dźwięk");
        Button btnHelp = barButton(bar, "?", "Pomoc");
        btnHelp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHelp(); }
        });
        btnPause.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePause(); }
        });
        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askReset(); }
        });
        btnEdit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editTimes(); }
        });
        btnSet.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        });
        btnSound.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sound = !sound;
                prefs.edit().putBoolean("sound", sound).apply();
                refresh();
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        int m = dp(6);
        lp.setMargins(m, m, m, m);
        main.addView(panels[0].root, lp);
        main.addView(bar, new LinearLayout.LayoutParams(-1, dp(70)));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp2.setMargins(m, m, m, m);
        main.addView(panels[1].root, lp2);
        setContentView(main);

        panels[1].root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int bo, int ol, int ot, int or, int ob) {
                panels[0].lastText = "";
                panels[1].lastText = "";
                refresh();
            }
        });
        refresh();
        if (clock.running()) handler.post(ticker);
        if (!prefs.getBoolean("help_seen", false)) {
            prefs.edit().putBoolean("help_seen", true).apply();
            showHelp();
        }
    }

    private void showHelp() {
        pauseIfRunning();
        new AlertDialog.Builder(this)
                .setTitle("Jak używać zegara")
                .setMessage("♟ START\nPołóż telefon między graczami. Gracz z CZARNYMI dotyka swojej połowy – rusza zegar BIAŁYCH. "
                        + "Od tej chwili każdy po swoim ruchu dotyka swojej połowy ekranu.\n\n"
                        + "🎨 KOLORY\nZielony – twój ruch, czas płynie.\nSzary – czekasz na ruch przeciwnika.\n"
                        + "Pomarańczowy, miga – zostało mniej niż 10 s.\nŻółty – pauza.\nCzerwony – czas minął (flaga).\n\n"
                        + "🔢 CO POKAZUJE EKRAN\nDuże cyfry – pozostały czas (poniżej 20 s z dziesiątymi częściami sekundy).\n"
                        + "Pasek – ile zostało z czasu początkowego.\nRUCHY – ile ruchów wykonałeś.\n"
                        + "TEN RUCH / OSTATNI RUCH – jak długo myślisz teraz / ile trwał twój poprzedni ruch.\n"
                        + "DODATEK / DO KONTROLI – dodatek za ruch albo ile ruchów zostało do kontroli czasu.\n\n"
                        + "🔘 PRZYCISKI\n⏸ Pauza – zatrzymuje zegar (np. wezwanie sędziego).\n↺ Nowa – nowa partia.\n"
                        + "± Korekta – ręczna zmiana czasu i liczby ruchów.\n⚙ Tempo – wybór tempa gry.\n🔊 Dźwięk – włącz/wyłącz.\n\n"
                        + "Ekran nie gaśnie, a czas liczy się dalej nawet po zamknięciu aplikacji.")
                .setPositiveButton("Rozumiem", null)
                .show();
    }

    private Button barButton(LinearLayout bar, String icon, String label) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setPadding(0, 0, 0, 0);
        b.setTag(label);
        setBarText(b, icon);
        bar.addView(b, new LinearLayout.LayoutParams(0, -1, 1f));
        return b;
    }

    private void setBarText(Button b, String icon) {
        String label = (String) b.getTag();
        android.text.SpannableString sp = new android.text.SpannableString(icon + "\n" + label);
        sp.setSpan(new android.text.style.RelativeSizeSpan(1.9f), 0, icon.length(), 0);
        sp.setSpan(new android.text.style.ForegroundColorSpan(0xFF90A4AE), icon.length(), sp.length(), 0);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setLineSpacing(0, 0.9f);
        b.setText(sp);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void onPress(int p) {
        long now = SystemClock.elapsedRealtime();
        boolean wasStarted = clock.started();
        if (clock.paused) {
            Toast.makeText(this, "Pauza – wznów przyciskiem ▶", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!clock.press(p, now)) return;
        if (clock.flagged != ChessClock.NONE) { onFlag(); refresh(); return; }
        feedback();
        panels[p].bounce();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        if (!wasStarted) refresh();
    }

    private void feedback() {
        if (sound && tone != null) tone.startTone(ToneGenerator.TONE_PROP_BEEP, 40);
        if (vibrate) vib(25);
    }

    private void vib(long ms) {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        else vibrator.vibrate(ms);
    }

    private void onFlag() {
        if (sound && tone != null) tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1200);
        if (vibrate) vib(700);
        saveState();
    }

    private void togglePause() {
        long now = SystemClock.elapsedRealtime();
        if (clock.running()) {
            clock.pause(now);
            handler.removeCallbacks(ticker);
        } else if (clock.paused) {
            clock.resume(now);
            handler.post(ticker);
        } else {
            return;
        }
        saveState();
        refresh();
    }

    private void askReset() {
        if (!clock.started()) { resetClock(); return; }
        pauseIfRunning();
        new AlertDialog.Builder(this)
                .setTitle("Nowa partia?")
                .setMessage("Zegar zostanie wyzerowany do tempa: " + clock.tc.describe())
                .setPositiveButton("Tak", (d, w) -> resetClock())
                .setNegativeButton("Nie", null)
                .show();
    }

    private void pauseIfRunning() {
        if (clock.running()) {
            clock.pause(SystemClock.elapsedRealtime());
            handler.removeCallbacks(ticker);
            refresh();
        }
    }

    private void resetClock() {
        handler.removeCallbacks(ticker);
        clock.reset(TimeControl.load(prefs));
        saveState();
        refresh();
    }

    private void openSettings() {
        if (clock.running()) {
            Toast.makeText(this, "Najpierw zatrzymaj zegar (⏸)", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivityForResult(new Intent(this, SettingsActivity.class), REQ_SETTINGS);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        vibrate = prefs.getBoolean("vibrate", true);
        sound = prefs.getBoolean("sound", true);
        if (req == REQ_SETTINGS && res == RESULT_OK) resetClock();
        refresh();
    }

    /** Korekta sędziowska czasu i liczby ruchów. */
    private void editTimes() {
        pauseIfRunning();
        long now = SystemClock.elapsedRealtime();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText[] t = new EditText[2], mv = new EditText[2];
        String[] names = {"Gracz u góry", "Gracz na dole"};
        for (int p = 0; p < 2; p++) {
            TextView l = new TextView(this);
            l.setText(names[p] + " – czas (g:mm:ss lub mm:ss) i ruchy");
            box.addView(l);
            LinearLayout row = new LinearLayout(this);
            t[p] = new EditText(this);
            t[p].setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
            t[p].setText(fmtEdit(Math.max(0, clock.display(p, now))));
            mv[p] = new EditText(this);
            mv[p].setInputType(InputType.TYPE_CLASS_NUMBER);
            mv[p].setText(String.valueOf(clock.moves[p]));
            row.addView(t[p], new LinearLayout.LayoutParams(0, -2, 2f));
            row.addView(mv[p], new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(row);
        }
        new AlertDialog.Builder(this)
                .setTitle("Korekta zegara")
                .setView(box)
                .setPositiveButton("Zapisz", (d, w) -> {
                    for (int p = 0; p < 2; p++) {
                        long ms = parseTime(t[p].getText().toString());
                        int moves;
                        try { moves = Integer.parseInt(mv[p].getText().toString().trim()); }
                        catch (NumberFormatException e) { moves = clock.moves[p]; }
                        if (ms >= 0) clock.setTime(p, ms, moves);
                    }
                    saveState();
                    refresh();
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    static long parseTime(String s) {
        try {
            String[] parts = s.trim().replace('.', ':').replace(',', ':').split(":");
            long sec = 0;
            for (String part : parts) sec = sec * 60 + Long.parseLong(part.trim());
            return sec * 1000;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static String fmtEdit(long ms) {
        long s = (ms + 999) / 1000;
        if (s >= 3600) return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    static String fmt(long ms) {
        if (ms <= 0) return "0:00.0";
        if (ms < 20000) return String.format(Locale.US, "0:%02d.%d", ms / 1000, (ms / 100) % 10);
        long s = (ms + 999) / 1000;
        if (s >= 3600) return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private static String fmtShort(long ms) {
        long s = ms / 1000;
        if (s >= 3600) return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private void refresh() {
        long now = SystemClock.elapsedRealtime();
        boolean blinkOn = (now / 400) % 2 == 0;
        TimeControl tc = clock.tc;
        for (int p = 0; p < 2; p++) {
            Panel pn = panels[p];
            long ms = clock.display(p, now);
            boolean isActive = clock.active == p;
            int fg = Color.WHITE;
            String status, caption = "POZOSTAŁY CZAS";
            boolean blink = false;
            if (clock.flagged == p) {
                pn.setBg(0xFFE53935, 0xFF7F0000); status = "⚑ CZAS MINĄŁ"; caption = "PRZEGRANA NA CZAS";
            } else if (clock.flagged != ChessClock.NONE) {
                pn.setBg(0xFF5C6BC0, 0xFF283593); status = "🏆 WYGRANA"; caption = "PRZECIWNIKOWI SKOŃCZYŁ SIĘ CZAS";
            } else if (!clock.started()) {
                pn.setBg(0xFF455A64, 0xFF263238); status = "GOTOWY"; caption = "CZAS NA PARTIĘ";
            } else if (isActive && clock.paused) {
                pn.setBg(0xFFFFCA28, 0xFFFF8F00); fg = 0xFF212121; status = "⏸ PAUZA";
            } else if (isActive && ms < 10000) {
                pn.setBg(blinkOn ? 0xFFFF7043 : 0xFFE64A19, 0xFFBF360C); status = "⚠ MAŁO CZASU"; blink = true;
            } else if (isActive) {
                pn.setBg(0xFF43A047, 0xFF1B5E20); status = "▶ TWÓJ RUCH"; blink = true;
            } else {
                pn.setBg(0xFF37474F, 0xFF1E272C); fg = 0xFFB0BEC5; status = "CZEKA";
            }
            pn.setStatus(status, blink);
            pn.status.setTextColor(fg);
            pn.setTime(fmt(ms), fg);
            pn.caption.setTextColor(fg);
            pn.caption.setText(caption);
            pn.caption.setAlpha(0.7f);

            String who;
            if (clock.white == ChessClock.NONE) who = p == 0 ? "Gracz 1" : "Gracz 2";
            else who = clock.white == p ? "♔  BIAŁE" : "♚  CZARNE";
            pn.name.setText(who);
            pn.name.setTextColor(fg);

            long ref = Math.max(tc.baseMs, 1);
            if (tc.stageMoves > 0 && clock.moves[p] >= tc.stageMoves) ref = Math.max(ref, tc.stageMs);
            pn.progress.set(ms / (float) ref, fg);

            if (!clock.started()) {
                pn.hint.setVisibility(View.VISIBLE);
                pn.hint.setText("Grasz czarnymi? Dotknij tutaj,\naby uruchomić zegar białych");
                pn.hint.setTextColor(fg);
                pn.stats.setVisibility(View.VISIBLE);
                pn.stat(0, tc.name.replaceAll("^\\S+ ", ""), "TEMPO");
                pn.stat(1, incText(tc), incCap(tc));
                pn.stat(2, tc.stageMoves > 0 ? "+" + tc.stageMs / 60000 + "'" : "—",
                        tc.stageMoves > 0 ? "PO " + tc.stageMoves + " RUCHACH" : "DRUGI OKRES");
            } else {
                pn.hint.setVisibility(View.GONE);
                pn.stat(0, String.valueOf(clock.moves[p]), "RUCHY");
                if (isActive && clock.flagged == ChessClock.NONE)
                    pn.stat(1, fmtShort(clock.thinking(p, now)), "TEN RUCH");
                else
                    pn.stat(1, clock.moves[p] > 0 ? fmtShort(clock.lastMove[p]) : "—", "OSTATNI RUCH");
                long dl = clock.delayLeft(p, now);
                if (dl > 0) pn.stat(2, (dl + 999) / 1000 + "s", "OPÓŹNIENIE");
                else if (tc.stageMoves > 0 && clock.moves[p] < tc.stageMoves)
                    pn.stat(2, String.valueOf(tc.stageMoves - clock.moves[p]), "DO KONTROLI");
                else pn.stat(2, incText(tc), incCap(tc));
            }
            for (int i = 0; i < 3; i++) { pn.statVal[i].setTextColor(fg); pn.statCap[i].setTextColor(fg); pn.statCap[i].setAlpha(0.7f); }
        }
        setBarText(btnPause, clock.paused ? "▶" : "⏸");
        btnPause.setTag(clock.paused ? "Wznów" : "Pauza");
        setBarText(btnPause, clock.paused ? "▶" : "⏸");
        btnPause.setEnabled(clock.running() || clock.paused);
        btnPause.setAlpha(btnPause.isEnabled() ? 1f : 0.35f);
        setBarText(btnSound, sound ? "🔊" : "🔇");
    }

    private static String incText(TimeControl tc) {
        return tc.incMs > 0 ? "+" + tc.incMs / 1000 + "s" : "—";
    }

    private static String incCap(TimeControl tc) {
        if (tc.incMs == 0) return "BEZ DODATKU";
        if (tc.mode == TimeControl.BRONSTEIN) return "BRONSTEIN";
        if (tc.mode == TimeControl.DELAY) return "OPÓŹNIENIE";
        return "DODATEK";
    }

    private void saveState() {
        SharedPreferences.Editor e = prefs.edit();
        clock.save(e, SystemClock.elapsedRealtime());
        e.apply();
    }

    @Override protected void onPause() {
        super.onPause();
        saveState();
    }

    @Override protected void onResume() {
        super.onResume();
        hideBars();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(ticker);
        if (tone != null) tone.release();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (clock.running()) {
            Toast.makeText(this, "Zegar chodzi – zatrzymaj go (⏸), aby wyjść", Toast.LENGTH_SHORT).show();
            return;
        }
        super.onBackPressed();
    }
}
