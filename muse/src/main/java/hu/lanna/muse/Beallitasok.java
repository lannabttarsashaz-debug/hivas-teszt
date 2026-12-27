package hu.lanna.muse;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A szülőnek: engedélyek és a Drive összekötése. Amíg nyitva van, a lebegő sárkány elbújik. */
public class Beallitasok extends Activity {

    private LinearLayout oldal, engedelyek;
    private float dp;
    private boolean kerte; // az értesítés engedélyét egyszer kérjük párbeszédben, utána a rendszerbeállításban

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Kincsek.elokeszit(this);
        dp = getResources().getDisplayMetrics().density;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF261C4F);
        oldal = oszlop();
        oldal.setPadding(px(20), px(48), px(20), px(40));
        sv.addView(oldal);
        setContentView(sv);

        szoveg(oldal, "A kis sárkány beállításai", 24, 0xFFFFE48A);
        gomb(oldal, "Vissza a kis sárkányhoz", this::finish);
        engedelyek = oszlop();
        oldal.addView(engedelyek);

        szoveg(oldal, "Ajándékok a Drive-ról", 20, 0xFFFFE48A);
        szoveg(oldal, "Ide illeszd be a script webcímét (a vége /exec):", 14, 0xFFE6DDF7);
        EditText cim = new EditText(this);
        cim.setText(Kincsek.cim(this));
        cim.setTextSize(14);
        cim.setTextColor(0xFF261C4F);
        cim.setBackgroundColor(0xFFFFFFFF);
        cim.setPadding(px(10), px(12), px(10), px(12));
        cim.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        oldal.addView(cim, new LinearLayout.LayoutParams(-1, -2));
        TextView all = szoveg(oldal, Kincsek.allapot(this), 14, 0xFF8CE99A);
        gomb(oldal, "Mentés és kipróbálás", () -> {
            if (!Kincsek.setCim(this, cim.getText().toString())) {
                all.setText("Ez nem jó webcím. Így kezdődik: https://script.google.com/ és /exec a vége.");
                return;
            }
            cim.setText(Kincsek.cim(this));
            all.setText("Nézem a mappákat, letöltöm a képeket…");
            Kincsek.szinkron(this, () -> all.setText(Kincsek.allapot(this)));
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Lebeges.elbujik();
        engedelyek.removeAllViews();
        boolean fole = Settings.canDrawOverlays(this), ert = getSystemService(NotificationManager.class).areNotificationsEnabled();
        if (!fole) {
            szoveg(engedelyek, "Hogy a többi app fölött lebeghessen, ezt kell engedélyezned:", 14, 0xFFFFB3B3);
            gomb(engedelyek, "Megjelenítés más appok fölött", () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        }
        if (!ert) {
            szoveg(engedelyek, "Az értesítés is kell, mert abból lehet kilépni:", 14, 0xFFFFB3B3);
            gomb(engedelyek, "Értesítés engedélyezése", () -> {
                if (Build.VERSION.SDK_INT >= 33 && !kerte) { kerte = true; requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1); }
                else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            });
        }
    }

    /** Bezáráskor előjön a sárkány, ha megvan minden engedély. */
    @Override
    public void finish() {
        if (Lebeges.mehet(this)) Lebeges.indit(this, false);
        super.finish();
    }

    private int px(float d) { return Math.round(d * dp); }

    private LinearLayout oszlop() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView szoveg(LinearLayout hova, String s, int meret, int szin) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(meret);
        t.setTextColor(szin);
        t.setPadding(0, px(meret > 18 ? 20 : 8), 0, px(8));
        hova.addView(t);
        return t;
    }

    private void gomb(LinearLayout hova, String s, Runnable mit) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(0xFF261C4F);
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xFFF3D98B);
        d.setCornerRadius(px(16));
        b.setBackground(d);
        b.setOnClickListener((View v) -> mit.run());
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, px(54));
        l.topMargin = l.bottomMargin = px(6);
        hova.addView(b, l);
    }
}
