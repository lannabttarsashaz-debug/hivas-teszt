package hu.lanna.muse;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.TextView;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** Teljes képernyős Muse: akkorára nő, amekkora kifér a kijelzőn. */
public class MainActivity extends Activity {

    private MuseView muse;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (route()) return;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (android.os.Build.VERSION.SDK_INT >= 28) { // a csillagos ég a kamera melletti sávba is kerüljön
            WindowManager.LayoutParams a = getWindow().getAttributes();
            a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(a);
        }

        muse = new MuseView(this, true);
        // koppintás: örül és ugrik; gyors dupla koppintás: almát eszik
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.addView(muse, new android.widget.FrameLayout.LayoutParams(-1, -1));

        // táncgomb: megnyomva folyamatosan táncol, újra megnyomva abbahagyja
        float dp = getResources().getDisplayMetrics().density;
        danceBtn = new TextView(this);
        danceBtn.setGravity(Gravity.CENTER);
        danceBtn.setTextSize(30);
        danceBtn.setTextColor(0xFFFFF4D6);
        styleDance(false);
        danceBtn.setOnClickListener(v -> styleDance(muse.toggleDance()));
        int size = (int) (72 * dp);
        android.widget.FrameLayout.LayoutParams lp =
                new android.widget.FrameLayout.LayoutParams(size, size, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = (int) (36 * dp);
        root.addView(danceBtn, lp);

        // holdacska: elindítja az esti kalandot
        TextView moonBtn = new TextView(this);
        moonBtn.setGravity(Gravity.CENTER);
        moonBtn.setTextSize(34);
        moonBtn.setText("🌙");
        GradientDrawable mbg = new GradientDrawable();
        mbg.setShape(GradientDrawable.OVAL);
        mbg.setColor(0xCC3D2A6B);
        mbg.setStroke((int) (2 * dp), 0xFFFFE9A8);
        moonBtn.setBackground(mbg);
        moonBtn.setElevation(6 * dp);
        moonBtn.setOnClickListener(v -> startActivity(new android.content.Intent(this, KalandActivity.class)));
        int msize = (int) (84 * dp);
        android.widget.FrameLayout.LayoutParams mlp =
                new android.widget.FrameLayout.LayoutParams(msize, msize, Gravity.BOTTOM | Gravity.START);
        mlp.bottomMargin = (int) (30 * dp);
        mlp.leftMargin = (int) (28 * dp);
        root.addView(moonBtn, mlp);
        setContentView(root);
    }

    private TextView danceBtn;

    /**
     * Megnyitáskor: ha be van kapcsolva, Muse lebegni kezd, mögötte indul a ChatGPT hangmódja.
     * Első indításkor a beállítások jönnek. Igaz, ha ez az ablak bezárult.
     */
    private boolean route() {
        if (getIntent().getBooleanExtra("stage", false)) return false;
        android.content.SharedPreferences prefs = getSharedPreferences("muse", MODE_PRIVATE);
        if (!prefs.getBoolean("setupSeen", false)) {
            prefs.edit().putBoolean("setupSeen", true).apply();
            startActivity(new android.content.Intent(this, SetupActivity.class));
            finish();
            return true;
        }
        if (!prefs.getBoolean("autoStart", false)) return false;
        if (!android.provider.Settings.canDrawOverlays(this) || !ChatGpt.installed(this)) {
            startActivity(new android.content.Intent(this, SetupActivity.class));
            finish();
            return true;
        }
        boolean helper = ChatGpt.helperInstalled(this) && "launch".equals(prefs.getString("way", "launch"));
        startForegroundService(new android.content.Intent(this, OverlayService.class)
                .putExtra(OverlayService.EXTRA_WAIT, helper)); // megvárja, míg a segítő elindítja a hangmódot
        ChatGpt.startSaved(this);
        finish();
        return true;
    }

    private void styleDance(boolean on) {
        float dp = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(on ? 0xFFD8A53A : 0x553D2A6B);
        bg.setStroke((int) (2 * dp), on ? 0xFFFFE9A8 : 0x99D8B76A);
        danceBtn.setBackground(bg);
        danceBtn.setText(on ? "♫" : "♪");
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
