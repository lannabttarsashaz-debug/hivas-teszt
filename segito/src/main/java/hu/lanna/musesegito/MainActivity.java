package hu.lanna.musesegito;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Egyetlen képernyő: elmagyarázza, mit csinál a segítő, és odavisz a bekapcsolásához. */
public class MainActivity extends Activity {
    @Override
    protected void onResume() {
        super.onResume();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF261C4F);
        int p = (int) (22 * dp);
        box.setPadding(p, (int) (40 * dp), p, p);

        boolean on = enabled();
        add(box, "Muse segítő ✨", 24, 0xFFF3D98B);
        add(box, "Amikor a Muse elindítja a ChatGPT-t, ez a segítő megnyomja helyetted a hangmód gombját. "
                + "Csak a ChatGPT ablakát látja, és csak akkor nyom, ha Muse az előtte lévő pár másodpercben kérte.", 15, 0xFFE6DDF7);
        add(box, on ? "Be van kapcsolva ✓" : "Még nincs bekapcsolva.", 17, on ? 0xFF8CE99A : 0xFFFFB3B3);
        if (!on) {
            add(box, "Bekapcsolás: Kisegítő lehetőségek → Telepített alkalmazások → Muse segítő → Be.\n\n"
                    + "Ha szürke és nem engedi: Beállítások → Alkalmazások → Muse segítő → jobb felső ⋮ → "
                    + "„Korlátozott beállítások engedélyezése”, aztán próbáld újra.", 14, 0xFFE6DDF7);
            Button b = new Button(this);
            b.setText("Kisegítő lehetőségek megnyitása");
            b.setAllCaps(false);
            b.setTextColor(0xFF261C4F);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFF3D98B);
            bg.setCornerRadius(14 * dp);
            b.setBackground(bg);
            b.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            box.addView(b);
        }
        add(box, "Napló (legfrissebb felül):", 15, 0xFFF3D98B);
        add(box, Naplo.get(this), 12, 0xFFE6DDF7);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setBackgroundColor(0xFF261C4F);
        sv.addView(box);
        setContentView(sv);
    }

    private boolean enabled() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName() + "/");
    }

    private void add(LinearLayout box, String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, 8, 0, 18);
        box.addView(t);
    }
}
