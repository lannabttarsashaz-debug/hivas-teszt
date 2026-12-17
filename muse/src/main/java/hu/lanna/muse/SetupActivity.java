package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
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

import java.util.List;

/** Muse beállításai: lebegés engedélye, a ChatGPT hangmód indításának kiválasztása. */
public class SetupActivity extends Activity {

    private SharedPreferences prefs;
    private LinearLayout box;
    private float dp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("muse", MODE_PRIVATE);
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

        text("Muse beállítások ✨", 24, 0xFFF3D98B);
        text("Ha bekapcsolod, a Muse ikonjára koppintva Muse lebegni kezd, mögötte pedig elindul a ChatGPT hangmódja.", 14, 0xFFE6DDF7);

        // 1. lebegés engedélye
        head("1. Lebegés engedélye");
        boolean overlay = Settings.canDrawOverlays(this);
        text(overlay ? "Megvan ✓" : "Kell a „Megjelenítés más appok fölött” engedély.", 14, overlay ? 0xFF8CE99A : 0xFFFFB3B3);
        if (!overlay) button("Engedély megadása", () -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));

        // 2. ChatGPT hangmód
        head("2. ChatGPT hangmód indítása");
        if (!ChatGpt.installed(this)) {
            text("Nem találom a ChatGPT appot a telefonon.", 14, 0xFFFFB3B3);
        } else {
            text("A ChatGPT nem ad hivatalos gombot a hangmódhoz, ezért több utat is kipróbálhatsz. "
                    + "Nyomd meg a „Kipróbálom” gombot. Ha elindult a hangmód, gyere vissza, és nyomd meg az „Ezt használjuk” gombot.", 13, 0xFFE6DDF7);
            String chosen = prefs.getString("way", "launch");
            List<ChatGpt.Way> ways = ChatGpt.ways(this);
            int n = 1;
            for (ChatGpt.Way w : ways) {
                boolean sel = w.id.equals(chosen);
                text((sel ? "✓ " : "") + n++ + ". " + w.label, 14, sel ? 0xFF8CE99A : 0xFFFFFFFF);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                Button tryB = smallButton("Kipróbálom", () -> {
                    if (!ChatGpt.start(this, w)) toastText("Ez az út nem indult el.");
                });
                Button useB = smallButton(sel ? "Ezt használjuk ✓" : "Ezt használjuk", () -> {
                    prefs.edit().putString("way", w.id).apply();
                    build();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                lp.rightMargin = (int) (8 * dp);
                row.addView(tryB, lp);
                row.addView(useB, new LinearLayout.LayoutParams(0, -2, 1));
                box.addView(row);
            }
        }

        text(ChatGpt.helperInstalled(this)
                ? "Muse segítő telepítve ✓ – sima megnyitásnál ő nyomja meg a hangmód gombját (ha be van kapcsolva a Kisegítő lehetőségeknél)."
                : "Ha csak a sima megnyitás működik: a Muse segítő appot telepítve ő nyomja meg helyetted a hangmód gombját.",
                13, ChatGpt.helperInstalled(this) ? 0xFF8CE99A : 0xFFE6DDF7);

        // 3. bekapcsolás
        head("3. Megnyitáskor");
        boolean auto = prefs.getBoolean("autoStart", false);
        text(auto ? "BE: Muse lebeg, és indul a ChatGPT hangmód." : "KI: Muse teljes képernyőn táncikál.", 14,
                auto ? 0xFF8CE99A : 0xFFE6DDF7);
        button(auto ? "Kikapcsolom" : "Bekapcsolom", () -> {
            prefs.edit().putBoolean("autoStart", !auto).apply();
            build();
        });

        head("Egyéb");
        button("Muse teljes képernyőn (táncgombbal)", () ->
                startActivity(new Intent(this, MainActivity.class).putExtra("stage", true)));
        button("Muse most a többi app fölött", () -> {
            if (!Settings.canDrawOverlays(this)) { toastText("Előbb add meg a lebegés engedélyét (1. pont)."); return; }
            startForegroundService(new Intent(this, OverlayService.class));
        });
        text("Tipp: a Muse ikont hosszan nyomva is eléred ezt az oldalt és a táncoló Muset. "
                + "Muset az értesítés „Muse pihen” gombjával lehet elküldeni.", 12, 0xAAE6DDF7);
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
