package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;


/** Beállítások: nézetek, lebegés engedélye. */
public class SetupActivity extends Activity {

    private LinearLayout box;
    private boolean lebegett;
    private float dp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (OverlayService.visible) { // a lebegő sárkány addig elbújik, bezáráskor visszajön
            lebegett = true;
            startService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_HIDE));
        }
        build();
    }

    @Override
    public void finish() {
        if (lebegett && MainActivity.canFloat(this)) startForegroundService(new Intent(this, OverlayService.class));
        super.finish();
    }

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF261C4F);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (20 * dp);
        box.setPadding(p, (int) (36 * dp), p, p);
        sv.addView(box);

        text("A kis sárkány beállításai ✨", 24, 0xFFF3D98B);

        head("A kis sárkány");
        button("Kék háttér (tánc, alvás)", () -> startActivity(new Intent(this, MainActivity.class).putExtra("stage", true)));
        button("Esti rutin ⏳", () -> startActivity(new Intent(this, RutinActivity.class)));
        button("Esti rutin szerkesztése ✏️", () -> startActivity(new Intent(this, RutinSzerkeszto.class)));
        button("Kockakaland 🎲", () -> startActivity(new Intent(this, KockaActivity.class)));

        head("Ajándékok a ChatGPT-től 🎁");
        text("A Drive mappát átadó webcím (Apps Script, a vége /exec):", 14, 0xFFE6DDF7);
        EditText cim = field(Ajandek.cim(this), 1);
        box.addView(cim);
        TextView all = text(Ajandek.allapot.isEmpty() ? (Ajandek.cim(this).isEmpty() ? "Még nincs összekötve." : "Webcím megadva.") : Ajandek.allapot, 14, 0xFF8CE99A);
        button("Mentés és kipróbálás", () -> {
            String s = cim.getText().toString().trim();
            if (!s.startsWith("https://script.google.com/")) { all.setText("Ez nem Apps Script webcím: https://script.google.com/ kezdetűnek kell lennie."); return; }
            Ajandek.setCim(this, s);
            all.setText("Letöltöm a képeket…");
            Ajandek.szinkron(this, () -> all.setText(Ajandek.allapot));
        });
        text("Amit nyeréskor a ChatGPT kiírva lát:", 14, 0xFFE6DDF7);
        EditText ker = field(Ajandek.keres(this), 4);
        box.addView(ker);
        button("Üzenet mentése", () -> { Ajandek.setKeres(this, ker.getText().toString()); toastText("Elmentve."); });
        if (Ajandek.var(this) > 0) button("Várt ajándék törlése (" + Ajandek.var(this) + ")", () -> { Ajandek.elvet(this); build(); });

        head("Lebegés más appok fölött");
        android.content.SharedPreferences prefs = getSharedPreferences("muse", MODE_PRIVATE);
        boolean lebeg = prefs.getBoolean("lebeg", true);
        text(lebeg ? "BE: megnyitáskor a kis sárkány mindig felül marad, a kezdőgomb sem tünteti el. Kilépni az értesítés „Kilépés” gombjával lehet."
                : "KI: sima appként nyílik meg.", 14, lebeg ? 0xFF8CE99A : 0xFFE6DDF7);
        button(lebeg ? "Lebegő mód kikapcsolása" : "Lebegő mód bekapcsolása", () -> {
            prefs.edit().putBoolean("lebeg", !lebeg).apply();
            build();
        });
        boolean overlay = Settings.canDrawOverlays(this);
        text(overlay ? "Engedély megvan ✓" : "Ehhez kell a „Megjelenítés más appok fölött” engedély.", 14, overlay ? 0xFF8CE99A : 0xFFFFB3B3);
        if (!overlay) button("Engedély megadása", () -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        if (!getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()) {
            text("Az értesítés is kell hozzá, mert azzal lehet kilépni.", 14, 0xFFFFB3B3);
            button("Értesítés engedélyezése", () -> startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
        }
        button("A kis sárkány most a többi app fölött", () -> {
            if (!MainActivity.canFloat(this)) { toastText("Előbb add meg a hiányzó engedélyt."); return; }
            startForegroundService(new Intent(this, OverlayService.class));
        });
        text("Lebegő módban az értesítés „Kilépés” gombjával lehet elküldeni. A 🌙 csak elaltatja.", 12, 0xAAE6DDF7);
        if (OverlayService.lastError != null) text(OverlayService.lastError, 12, 0xFFFFB3B3);

        setContentView(sv);
    }

    private EditText field(String value, int lines) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(14);
        e.setTextColor(0xFF261C4F);
        e.setBackgroundColor(0xFFFFFFFF);
        int p = (int) (10 * dp);
        e.setPadding(p, p, p, p);
        e.setSaveEnabled(false);
        if (lines == 1) e.setSingleLine(true); else { e.setMinLines(lines); e.setGravity(android.view.Gravity.TOP); }
        return e;
    }

    private void head(String s) {
        TextView t = text(s, 18, 0xFFF3D98B);
        t.setPadding(0, (int) (22 * dp), 0, (int) (6 * dp));
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, (int) (4 * dp), 0, (int) (4 * dp));
        box.addView(t);
        return t;
    }

    private Button smallButton(String s, Runnable r) {
        Button bt = new Button(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTextColor(0xFF261C4F);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFF3D98B);
        bg.setCornerRadius(14 * dp);
        bt.setBackground(bg);
        bt.setOnClickListener(v -> r.run());
        return bt;
    }

    private void button(String s, Runnable r) {
        Button bt = smallButton(s, r);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (6 * dp);
        box.addView(bt, lp);
    }

    private void toastText(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show();
    }
}
