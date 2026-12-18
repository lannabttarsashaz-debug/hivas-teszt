package hu.lanna.emosegito;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Beállítások, próbagombok és napló. */
public class MainActivity extends Activity {

    private LinearLayout box;
    private float dp;
    private final Handler h = new Handler(Looper.getMainLooper());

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
        sv.setBackgroundColor(0xFF1B1F3B);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (18 * dp);
        box.setPadding(p, (int) (36 * dp), p, p);
        sv.addView(box);

        text("EMO segéd 🤖", 24, 0xFF8FD3FF);
        text("Az AI parancsait (pl. „vidam”) továbbadja EMO-nak: megnyomja a gombot az EMO app Emo Theater képernyőjén.", 14, 0xFFDDE6FF);

        // 1. Kéz
        head("1. A „kéz” (Kisegítő lehetőségek)");
        boolean kez = EmoKezService.peldany != null;
        text(kez ? "Bekapcsolva ✓" : "Még nincs bekapcsolva.", 15, kez ? 0xFF8CE99A : 0xFFFFB3B3);
        if (!kez) {
            text("Kisegítő lehetőségek → Telepített alkalmazások → EMO segéd → Be.\nHa szürke: Beállítások → Alkalmazások → EMO segéd → jobb felső ⋮ → „Korlátozott beállítások engedélyezése”.", 13, 0xFFDDE6FF);
            gomb("Kisegítő lehetőségek megnyitása", () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        }

        // 2. Fül
        head("2. A „fül” (parancsok fogadása)");
        boolean fut = CsatornaService.fut;
        text(fut ? "Figyel ✓ – nyisd meg az EMO appot az Emo Theater képernyőn, fekve, és hagyd elöl." : "Nem figyel.", 15, fut ? 0xFF8CE99A : 0xFFFFB3B3);
        gomb(fut ? "Figyelés leállítása" : "Figyelés indítása", () -> {
            if (fut) startService(new Intent(this, CsatornaService.class).setAction(CsatornaService.ACTION_STOP));
            else startForegroundService(new Intent(this, CsatornaService.class));
            h.postDelayed(this::build, 400);
        });
        boolean ebren = getSharedPreferences("beall", MODE_PRIVATE).getBoolean("ebren", true);
        gomb(ebren ? "Képernyő ébren tartása figyelés közben: BE ✓" : "Képernyő ébren tartása figyelés közben: KI", () -> {
            getSharedPreferences("beall", MODE_PRIVATE).edit().putBoolean("ebren", !ebren).apply();
            build();
        });
        String cs = CsatornaService.csatorna(this);
        text("Csatorna (ezt kell majd megadni az AI összekötésénél):\n" + cs, 14, 0xFFFFE08A);
        gomb("Csatorna nevének másolása", () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("csatorna", cs));
            Toast.makeText(this, "Kimásolva", Toast.LENGTH_SHORT).show();
        });

        // 3. Próba
        head("3. Próba kézzel");
        text("Nyisd meg előbb az EMO appban az Emo Theater képernyőt, aztán gyere vissza ide, és nyomj meg egy gombot. "
                + "Utána 6 mp-ed van visszaváltani az EMO appra a legutóbbi appok gombbal (ne az ikonjával!), és akkor megnyomja ott a gombot.\n\n"
                + "Még jobb próba, amihez nem kell appot váltani: indítsd el a figyelést (2. pont), hagyd elöl az Emo Theatert, "
                + "és egy MÁSIK eszközön nyisd meg böngészőben: ntfy.sh/" + CsatornaService.csatorna(this)
                + " – ott írd be például: vidam, és küldd el.", 13, 0xFFDDE6FF);
        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        for (Parancsok.Gomb pg : Parancsok.MIND.values()) {
            Button bt = kisGomb(pg.nev, () -> {
                EmoKezService k = EmoKezService.peldany;
                if (k == null) { Toast.makeText(this, "Előbb kapcsold be a kezet (1. pont)", Toast.LENGTH_LONG).show(); return; }
                // az EMO appot nem indítjuk újra (attól megszakad a kapcsolat): te váltasz vissza rá
                Toast.makeText(this, "6 mp múlva nyomok: válts vissza az EMO appra a legutóbbi appok gombbal!", Toast.LENGTH_LONG).show();
                h.postDelayed(() -> k.parancs(pg.id), 6000);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(4, 4, 4, 4);
            g.addView(bt, lp);
        }
        box.addView(g);

        head("Parancsok listája (az AI-nak)");
        text(Parancsok.lista(), 12, 0xFFDDE6FF);

        head("Napló (legfrissebb felül)");
        text(Naplo.get(this), 12, 0xFFDDE6FF);
        setContentView(sv);
    }

    private void head(String s) {
        TextView t = text(s, 18, 0xFF8FD3FF);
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

    private Button kisGomb(String s, Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFF1B1F3B);
        b.setTextSize(13);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF8FD3FF);
        bg.setCornerRadius(12 * dp);
        b.setBackground(bg);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private void gomb(String s, Runnable r) {
        Button b = kisGomb(s, r);
        b.setTextSize(15);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (6 * dp);
        box.addView(b, lp);
    }
}
