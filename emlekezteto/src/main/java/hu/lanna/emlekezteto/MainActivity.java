package hu.lanna.emlekezteto;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.ContactsContract;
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

import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_PHONE = 1;
    private static final int REQ_NOTIF = 2;
    private static final int REQ_CONTACT = 3;

    private static final int ROSE = Color.parseColor("#B76E79");
    private static final int DARK = Color.parseColor("#3A2E39");
    private static final int MUTED = Color.parseColor("#6B5B66");
    private static final int OK = Color.parseColor("#2E7D32");
    private static final int WARN = Color.parseColor("#B00020");

    private LinearLayout checksBox, kivetelBox, naploBox;
    private Switch enabledSwitch;
    private boolean phoneAsked = false, notifAsked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Alerter.createChannel(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#FBF6F4"));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(28), dp(18), dp(40));
        scroll.addView(root);

        TextView title = text("Felvétel emlékeztető", 24, true);
        title.setTextColor(ROSE);
        root.addView(title);
        root.addView(small("Minden hívás végén rezgéssel és értesítéssel szól, hogy állítsd le az órán a felvételt – "
                + "kivéve a lenti listán szereplő számoknál. A hangerőhöz és a némításhoz nem nyúl."));

        // Figyelés be/ki
        LinearLayout card = card();
        enabledSwitch = new Switch(this);
        enabledSwitch.setText("Figyelés bekapcsolva");
        enabledSwitch.setTextSize(18);
        enabledSwitch.setTextColor(DARK);
        enabledSwitch.setTypeface(Typeface.DEFAULT_BOLD);
        enabledSwitch.setChecked(Store.enabled(this));
        enabledSwitch.setOnCheckedChangeListener((b, on) -> {
            Store.setEnabled(this, on);
            enabledSwitch.setText(on ? "Figyelés bekapcsolva" : "Figyelés kikapcsolva");
        });
        enabledSwitch.setText(Store.enabled(this) ? "Figyelés bekapcsolva" : "Figyelés kikapcsolva");
        card.addView(enabledSwitch);
        root.addView(card);

        // Ellenőrzés
        root.addView(header("Beállítások ellenőrzése"));
        checksBox = new LinearLayout(this);
        checksBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(checksBox);

        // Kivétellista
        root.addView(header("Kivételek (családtagok)"));
        root.addView(small("Ezeknél a számoknál nem jelez."));
        kivetelBox = new LinearLayout(this);
        kivetelBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(kivetelBox);
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        Button fromContacts = button("+ Névjegyzékből");
        fromContacts.setOnClickListener(v -> pickContact());
        Button manual = button("+ Szám beírása");
        manual.setOnClickListener(v -> manualAdd());
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
        half.rightMargin = dp(6);
        addRow.addView(fromContacts, half);
        addRow.addView(manual, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(addRow);

        // Egyéb beállítás
        root.addView(header("Egyéb"));
        CheckBox skip = new CheckBox(this);
        skip.setText("Ne jelezzen, ha a hívás nem jött létre (pl. nem vették fel, amit hívtál)");
        skip.setTextColor(DARK);
        skip.setTextSize(15);
        skip.setChecked(Store.skipUnconnected(this));
        skip.setOnCheckedChangeListener((b, on) -> Store.setSkipUnconnected(this, on));
        root.addView(skip);

        // Teszt
        root.addView(header("Kipróbálás"));
        Button test = button("Jelzés kipróbálása (3 mp múlva)");
        test.setOnClickListener(v -> {
            Toast.makeText(this, "3 másodperc múlva jelez – kapcsold ki a képernyőt, ha úgy akarod látni.", Toast.LENGTH_LONG).show();
            new Handler(Looper.getMainLooper()).postDelayed(() -> Alerter.alert(getApplicationContext(), "teszt"), 3000);
        });
        root.addView(test);

        // Napló
        root.addView(header("Utolsó hívások"));
        naploBox = new LinearLayout(this);
        naploBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(naploBox);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshChecks();
        refreshKivetelek();
        refreshNaplo();
    }

    // ---------- ellenőrzések ----------

    private boolean hasPhone() {
        return checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasNotif() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;
        return getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
    }

    private boolean hasBattery() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void refreshChecks() {
        checksBox.removeAllViews();
        checksBox.addView(checkRow("Telefon és hívásnapló", "ebből tudja, hogy vége a hívásnak, és kivel volt",
                hasPhone(), v -> {
                    if (phoneAsked) openAppSettings();
                    else {
                        phoneAsked = true;
                        requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE,
                                Manifest.permission.READ_CALL_LOG}, REQ_PHONE);
                    }
                }));
        checksBox.addView(checkRow("Értesítések", "a felugró „Állítsd le a felvételt!” üzenethez",
                hasNotif(), v -> {
                    if (Build.VERSION.SDK_INT >= 33 && !notifAsked) {
                        notifAsked = true;
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
                    } else {
                        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                    }
                }));
        checksBox.addView(checkRow("Akkumulátor: korlátlan", "különben a Samsung idővel elaltatja, és nem jelez",
                hasBattery(), v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        openAppSettings();
                    }
                }));
    }

    private void openAppSettings() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshChecks();
    }

    private View checkRow(String label, String why, boolean ok, View.OnClickListener fix) {
        LinearLayout c = card();
        TextView t = text((ok ? "✅ " : "⚠️ ") + label, 16, true);
        t.setTextColor(ok ? OK : WARN);
        c.addView(t);
        c.addView(small(why));
        if (!ok) {
            Button b = button("Beállítás");
            b.setOnClickListener(fix);
            c.addView(b);
        }
        return c;
    }

    // ---------- kivétellista ----------

    private void refreshKivetelek() {
        kivetelBox.removeAllViews();
        List<Store.Kivetel> list = Store.kivetelek(this);
        if (list.isEmpty()) {
            kivetelBox.addView(small("Még nincs kivétel."));
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            Store.Kivetel k = list.get(i);
            LinearLayout row = card();
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(text(k.nev.isEmpty() ? k.szam : k.nev, 16, true));
            if (!k.nev.isEmpty()) texts.addView(small(k.szam));
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            Button del = button("Törlés");
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage("Törlöd a kivételek közül: " + (k.nev.isEmpty() ? k.szam : k.nev) + "?")
                    .setPositiveButton("Törlés", (d, w) -> { Store.removeKivetel(this, idx); refreshKivetelek(); })
                    .setNegativeButton("Mégse", null)
                    .show());
            row.addView(del, new LinearLayout.LayoutParams(-2, -2));
            kivetelBox.addView(row);
        }
    }

    private void pickContact() {
        Intent i = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        try {
            startActivityForResult(i, REQ_CONTACT);
        } catch (Exception e) {
            Toast.makeText(this, "Nem sikerült megnyitni a névjegyzéket.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CONTACT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        String[] cols = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor c = getContentResolver().query(data.getData(), cols, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String nev = c.getString(0);
                String szam = c.getString(1);
                Store.addKivetel(this, nev == null ? "" : nev, szam);
                refreshKivetelek();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Nem sikerült beolvasni a névjegyet.", Toast.LENGTH_LONG).show();
        }
    }

    private void manualAdd() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText nev = new EditText(this);
        nev.setHint("Név (pl. Anyu)");
        EditText szam = new EditText(this);
        szam.setHint("Telefonszám");
        szam.setInputType(InputType.TYPE_CLASS_PHONE);
        box.addView(nev);
        box.addView(szam);
        new AlertDialog.Builder(this)
                .setTitle("Kivétel hozzáadása")
                .setView(box)
                .setPositiveButton("Hozzáadás", (d, w) -> {
                    String s = szam.getText().toString().trim();
                    if (Store.digits(s).length() < 6) {
                        Toast.makeText(this, "Ez nem tűnik telefonszámnak.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Store.addKivetel(this, nev.getText().toString().trim(), s);
                    refreshKivetelek();
                })
                .setNegativeButton("Mégse", null)
                .show();
    }

    // ---------- napló ----------

    private void refreshNaplo() {
        naploBox.removeAllViews();
        List<String> sorok = Store.naplo(this);
        if (sorok.isEmpty()) {
            naploBox.addView(small("Még nem volt hívás, amióta az app fent van."));
            return;
        }
        for (String s : sorok) naploBox.addView(small(s));
    }

    // ---------- UI-segédek ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(DARK);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    private TextView small(String s) {
        TextView t = text(s, 13, false);
        t.setTextColor(MUTED);
        return t;
    }

    private TextView header(String s) {
        TextView t = text(s, 18, true);
        t.setTextColor(ROSE);
        t.setPadding(0, dp(22), 0, dp(4));
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Color.parseColor("#E8D5D0"));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ROSE);
        bg.setCornerRadius(dp(10));
        b.setBackground(bg);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }
}
