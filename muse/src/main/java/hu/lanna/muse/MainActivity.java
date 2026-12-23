package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A kék, csillagos nézet: a kis sárkány teljes képernyőn.
 * Gombok: 🌙 elalszik / felébred, ♪ tánc, 🎲 kockakaland, 📖 esti kaland.
 */
public class MainActivity extends Activity {

    private MuseView muse;
    private TextView danceBtn, moonBtn;
    private float dp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (startFloating()) return;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (android.os.Build.VERSION.SDK_INT >= 28) { // a csillagos ég a kamera melletti sávba is kerüljön
            WindowManager.LayoutParams a = getWindow().getAttributes();
            a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(a);
        }
        dp = getResources().getDisplayMetrics().density;

        muse = new MuseView(this, true);
        // koppintás: aranyos mozdulat; gyors dupla koppintás: almát eszik
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        FrameLayout root = new FrameLayout(this);
        root.addView(muse, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);

        moonBtn = button("🌙");
        moonBtn.setOnClickListener(v -> {
            boolean asleep = muse.toggleSleep();
            style(moonBtn, asleep);
            style(danceBtn, false);
            danceBtn.setText("♪");
        });
        danceBtn = button("♪");
        danceBtn.setOnClickListener(v -> {
            boolean on = muse.toggleDance();
            style(danceBtn, on);
            danceBtn.setText(on ? "♫" : "♪");
            style(moonBtn, false);
        });
        TextView dice = button("🎲");
        dice.setOnClickListener(v -> startActivity(new Intent(this, KockaActivity.class)));
        TextView story = button("📖");
        story.setOnClickListener(v -> startActivity(new Intent(this, KalandActivity.class)));

        for (TextView t : new TextView[]{moonBtn, danceBtn, dice, story}) {
            int size = (int) (70 * dp);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.leftMargin = lp.rightMargin = (int) (10 * dp);
            bar.addView(t, lp);
        }
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        blp.bottomMargin = (int) (34 * dp);
        root.addView(bar, blp);
        setContentView(root);
    }

    /**
     * Lebegő mód (alapból be): a kis sárkány a többi app fölé kerül, ez az ablak bezárul.
     * Ha még nincs engedély, a beállítások jönnek. Igaz, ha ez az ablak bezárult.
     */
    private boolean startFloating() {
        if (getIntent().getBooleanExtra("stage", false)) return false; // parancsikonról: sima nézet
        if (!getSharedPreferences("muse", MODE_PRIVATE).getBoolean("lebeg", true)) return false;
        if (!android.provider.Settings.canDrawOverlays(this)) {
            startActivity(new Intent(this, SetupActivity.class));
        } else {
            startForegroundService(new Intent(this, OverlayService.class));
        }
        finish();
        return true;
    }

    private TextView button(String s) {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(28);
        t.setTextColor(0xFFFFF4D6);
        t.setText(s);
        t.setElevation(6 * dp);
        style(t, false);
        return t;
    }

    private void style(TextView t, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(on ? 0xFFD8A53A : 0x553D2A6B);
        bg.setStroke((int) (2 * dp), on ? 0xFFFFE9A8 : 0x99D8B76A);
        t.setBackground(bg);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
