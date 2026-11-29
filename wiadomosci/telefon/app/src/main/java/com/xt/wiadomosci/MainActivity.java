package com.xt.wiadomosci;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ekran ustawień: dostęp do powiadomień, zegarek, aplikacje, test. */
public class MainActivity extends Activity {
    private static final int REQ_BT = 1;
    private Prefs prefs;
    private LinearLayout root;
    private TextView accessStatus, deviceStatus, lastSent, listenerStatus, logView;
    private EditText deviceEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, dp(40));
        scroll.addView(root);
        setContentView(scroll);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void build() {
        title("Wiadomości na zegarek", 22);
        text("Powiadomienia z komunikatorów trafiają do aplikacji „Wiadomości” na Redmi Watch 4 przez Gadgetbridge.", false);

        header("1. Dostęp do powiadomień");
        accessStatus = text("", true);
        listenerStatus = text("", false);
        button("Włącz dostęp do powiadomień", v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        button("Napraw odbiór powiadomień", v -> rebind());
        text("Jeśli „Wiadomości” są na liście wyszarzone (Android 13+): Ustawienia → Aplikacje → Wiadomości → menu ⋮ → „Zezwól na ustawienia z ograniczeniami”, potem spróbuj jeszcze raz.", false);

        header("2. Zegarek");
        deviceStatus = text("", true);
        button("Wykryj zegarek", v -> detect());
        deviceEdit = new EditText(this);
        deviceEdit.setHint("albo wpisz adres, np. E4:7B:12:34:56:78");
        deviceEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        deviceEdit.setText(prefs.device());
        root.addView(deviceEdit);
        button("Zapisz adres", v -> {
            prefs.setDevice(deviceEdit.getText().toString());
            refresh();
        });
        text("Adres zegarka jest też w Gadgetbridge: przytrzymaj zegarek → informacje o urządzeniu.", false);

        header("3. Gadgetbridge i aplikacja na zegarku");
        text("• Gadgetbridge w wersji 2026.11 lub nowszej, połączony z zegarkiem.\n"
                + "• W Gadgetbridge: ustawienia zegarka (ikona zębatki) → włącz „Allow messages to watch apps”.\n"
                + "• Na zegarku zainstaluj Wiadomosci.rpk (Gadgetbridge → menedżer aplikacji albo otwórz plik .rpk Gadgetbridge'em).", false);

        header("4. Z jakich aplikacji");
        Set<String> on = prefs.apps();
        for (Map.Entry<String, String> e : Prefs.KNOWN.entrySet()) {
            final String pkg = e.getKey();
            CheckBox cb = new CheckBox(this);
            boolean installed = installed(pkg);
            cb.setText(e.getValue() + (installed ? "" : "  (brak na telefonie)"));
            cb.setChecked(on.contains(pkg));
            cb.setOnCheckedChangeListener((b, checked) -> prefs.setApp(pkg, checked));
            root.addView(cb);
        }
        CheckBox all = new CheckBox(this);
        all.setText("Wszystkie inne aplikacje");
        all.setChecked(prefs.allApps());
        all.setOnCheckedChangeListener((b, checked) -> prefs.setAllApps(checked));
        root.addView(all);

        header("5. Wysyłanie");
        Switch sw = new Switch(this);
        sw.setText("Wysyłaj wiadomości na zegarek");
        sw.setChecked(prefs.enabled());
        sw.setOnCheckedChangeListener((b, checked) -> prefs.setEnabled(checked));
        root.addView(sw);
        button("Wyślij wiadomość testową", v -> test());
        lastSent = text("", false);

        header("6. Dziennik");
        text("Ostatnie powiadomienia z komunikatorów i co się z nimi stało (bez treści). "
                + "Wiadomość testowa tu nie trafia, bo nie przechodzi przez odczyt powiadomień.", false);
        button("Odśwież dziennik", v -> refresh());
        button("Wyczyść dziennik", v -> { prefs.clearLog(); refresh(); });
        logView = text("", false);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(13);
    }

    private void rebind() {
        try {
            android.service.notification.NotificationListenerService.requestRebind(
                    new ComponentName(this, NotifService.class));
            Toast.makeText(this, "Poproszono system o ponowne podłączenie. Jeśli dalej nie działa: wyłącz i włącz dostęp do powiadomień dla Wiadomości.", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Wyłącz i włącz dostęp do powiadomień dla Wiadomości.", Toast.LENGTH_LONG).show();
        }
        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    private void refresh() {
        boolean access = hasAccess();
        accessStatus.setText(access ? "✔ Dostęp włączony" : "✘ Brak dostępu do powiadomień");
        accessStatus.setTextColor(access ? Color.rgb(30, 140, 60) : Color.rgb(200, 40, 40));
        String dev = prefs.device();
        deviceStatus.setText(dev.isEmpty() ? "✘ Nie wybrano zegarka" : "✔ Zegarek: " + dev);
        deviceStatus.setTextColor(dev.isEmpty() ? Color.rgb(200, 40, 40) : Color.rgb(30, 140, 60));
        if (deviceEdit != null && !dev.equals(deviceEdit.getText().toString())) deviceEdit.setText(dev);
        String ls = prefs.listener();
        listenerStatus.setText("Odbiór powiadomień: " + (ls.isEmpty() ? "jeszcze się nie uruchomił" : ls));
        String log = prefs.logText();
        logView.setText(log.isEmpty() ? "(pusto – żadne powiadomienie z komunikatora jeszcze nie dotarło do aplikacji)" : log);
        String last = prefs.lastSent();
        lastSent.setText(last.isEmpty() ? "Jeszcze nic nie wysłano." : "Ostatnio wysłano: " + last);
    }

    private boolean hasAccess() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(new ComponentName(this, NotifService.class).flattenToString());
    }

    private void test() {
        if (prefs.device().isEmpty()) {
            Toast.makeText(this, "Najpierw wybierz zegarek (krok 2).", Toast.LENGTH_LONG).show();
            return;
        }
        long ts = System.currentTimeMillis();
        int nr = prefs.nextTestNumber();
        String title = "Test #" + nr;
        String json = Payload.build(Payload.id(getPackageName(), title, "test", ts), getPackageName(),
                "Wiadomości", title,
                "Działa! Wiadomość testowa nr " + nr + " przyszła z telefonu przez Gadgetbridge. Zażółć gęślą jaźń 👍", ts);
        Sender.send(this, prefs.device(), Payload.withPrev(json, prefs.recent()));
        prefs.pushRecent(json);
        Toast.makeText(this, "Wysłano „" + title + "”. Sprawdź, czy pojawił się na zegarku.", Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------ zegarek
    private void detect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            return;
        }
        BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null) {
            Toast.makeText(this, "Brak Bluetooth.", Toast.LENGTH_LONG).show();
            return;
        }
        final List<String> names = new ArrayList<>();
        final List<String> addrs = new ArrayList<>();
        try {
            for (BluetoothDevice d : ad.getBondedDevices()) {
                String name = d.getName() == null ? "" : d.getName();
                names.add(name.isEmpty() ? d.getAddress() : name + "  (" + d.getAddress() + ")");
                addrs.add(d.getAddress());
            }
        } catch (SecurityException e) {
            Toast.makeText(this, "Brak zgody na Bluetooth.", Toast.LENGTH_LONG).show();
            return;
        }
        // najpierw zegarki Redmi/Xiaomi
        for (int i = 0; i < names.size(); i++) {
            String low = names.get(i).toLowerCase();
            if (low.contains("redmi watch") || low.contains("xiaomi watch")) {
                prefs.setDevice(addrs.get(i));
                refresh();
                Toast.makeText(this, "Wybrano: " + names.get(i), Toast.LENGTH_LONG).show();
                return;
            }
        }
        if (names.isEmpty()) {
            Toast.makeText(this, "Nie znaleziono sparowanych urządzeń. Wpisz adres ręcznie.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Wybierz zegarek")
                .setItems(names.toArray(new String[0]), (dlg, which) -> {
                    prefs.setDevice(addrs.get(which));
                    refresh();
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_BT && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            detect();
        }
    }

    // ------------------------------------------------------------ widoki
    private boolean installed(String pkg) {
        try {
            getPackageManager().getApplicationInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void title(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(8));
        root.addView(t);
    }

    private void header(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(4));
        root.addView(t);
    }

    private TextView text(String s, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        root.addView(t);
        return t;
    }

    private void button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        root.addView(b);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
