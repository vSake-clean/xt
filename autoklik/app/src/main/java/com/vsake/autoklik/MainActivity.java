package com.vsake.autoklik;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

public class MainActivity extends Activity {

    private LinearLayout root, listBox;
    private TextView info;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(p, p, p, p);
        sv.addView(root);
        setContentView(sv);

        TextView title = new TextView(this);
        title.setText("AutoKlik");
        title.setTextSize(26);
        root.addView(title);

        info = new TextView(this);
        info.setPadding(0, p / 2, 0, p / 2);
        root.addView(info);

        Button acc = new Button(this);
        acc.setText("1. Włącz usługę dostępności AutoKlik");
        acc.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(acc);

        Button show = new Button(this);
        show.setText("2. Pokaż pływający panel");
        show.setOnClickListener(v -> {
            if (ClickService.instance != null) { ClickService.instance.showPanel(); moveTaskToBack(true); }
            else startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        root.addView(show);

        TextView help = new TextView(this);
        help.setText("\nPanel: ● nagrywaj · ■ zapisz / zatrzymaj · ▶ odtwarzaj w kółko · ✕ ukryj · ☰ przeciągnij.\n"
                + "Podczas nagrywania ekran ma czerwoną ramkę – klikaj i przewijaj normalnie, wszystko się zapisuje.\n");
        root.addView(help);

        root.addView(label("Ile powtórzeń (0 = bez końca):"));
        root.addView(number(String.valueOf(Store.getRepeats(this)), s -> Store.setRepeats(this, (int) s)));
        root.addView(label("Przerwa między powtórzeniami (ms):"));
        root.addView(number(String.valueOf(Store.getPause(this)), s -> Store.setPause(this, s)));

        TextView h = label("\nZapisane nagrania:");
        h.setTextSize(18);
        root.addView(h);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);
    }

    interface LongSetter { void set(long v); }

    private TextView label(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        return tv;
    }

    private EditText number(String val, LongSetter setter) {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(val);
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                try { setter.set(Long.parseLong(s.toString())); } catch (Exception ignored) { }
            }
        });
        return e;
    }

    @Override
    protected void onResume() {
        super.onResume();
        info.setText(ClickService.instance != null
                ? "✓ Usługa włączona"
                : "✗ Usługa wyłączona – włącz „AutoKlik” w ustawieniach dostępności (Zainstalowane aplikacje).");
        info.setTextColor(ClickService.instance != null ? 0xFF2E7D32 : 0xFFC62828);
        refreshList();
    }

    private void refreshList() {
        listBox.removeAllViews();
        List<Store.Recording> all = Store.load(this);
        int sel = Store.getSelected(this);
        if (all.isEmpty()) { listBox.addView(label("(brak – nagraj coś na panelu)")); }
        for (int i = 0; i < all.size(); i++) {
            final int idx = i;
            Store.Recording r = all.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, 12, 0, 12);
            if (i == sel) row.setBackgroundColor(0x2266BB6A);

            TextView name = new TextView(this);
            name.setText((i == sel ? "▶ " : "") + r.name + "  (" + r.moves.size() + " ruchów)");
            name.setTextSize(16);
            name.setTextColor(Color.BLACK);
            row.addView(name);

            LinearLayout btns = new LinearLayout(this);
            btns.addView(small("Wybierz", v -> { Store.setSelected(this, idx); refreshAll(); }));
            btns.addView(small("Ruchy", v -> showMoves(r)));
            btns.addView(small("Nazwa", v -> rename(idx, r.name)));
            btns.addView(small("Usuń", v -> new AlertDialog.Builder(this)
                    .setMessage("Usunąć „" + r.name + "”?")
                    .setPositiveButton("Usuń", (d, w) -> {
                        List<Store.Recording> l = Store.load(this);
                        l.remove(idx);
                        Store.saveAll(this, l);
                        int s = Store.getSelected(this);
                        if (s == idx) Store.setSelected(this, l.size() - 1);
                        else if (s > idx) Store.setSelected(this, s - 1);
                        refreshAll();
                    })
                    .setNegativeButton("Anuluj", null).show()));
            row.addView(btns);
            listBox.addView(row);
        }
    }

    private void refreshAll() {
        refreshList();
        if (ClickService.instance != null) ClickService.instance.refresh();
    }

    private Button small(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private void showMoves(Store.Recording r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < r.moves.size(); i++) {
            Store.Move m = r.moves.get(i);
            sb.append(i + 1).append(". po ").append(String.format("%.1f", m.delay / 1000.0)).append(" s: ")
              .append(m.describe()).append('\n');
        }
        new AlertDialog.Builder(this).setTitle(r.name).setMessage(sb.toString())
                .setPositiveButton("OK", null).show();
    }

    private void rename(int idx, String old) {
        EditText e = new EditText(this);
        e.setText(old);
        new AlertDialog.Builder(this).setTitle("Nazwa nagrania").setView(e)
                .setPositiveButton("Zapisz", (d, w) -> {
                    List<Store.Recording> l = Store.load(this);
                    l.get(idx).name = e.getText().toString();
                    Store.saveAll(this, l);
                    refreshAll();
                })
                .setNegativeButton("Anuluj", null).show();
    }
}
