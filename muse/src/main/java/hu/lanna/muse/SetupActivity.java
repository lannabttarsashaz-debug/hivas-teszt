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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;


/** Beállítások: nézetek, lebegés engedélye. */
public class SetupActivity extends Activity {

    private LinearLayout box;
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
        build();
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
