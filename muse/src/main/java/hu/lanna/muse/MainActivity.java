package hu.lanna.muse;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

/** Teljes képernyős Muse (kihajtott telefonon vagy a külső kijelzőn), és a beállítások. */
public class MainActivity extends Activity {

    private MuseView muse;
    private AudioMeter meter;
    private SharedPreferences prefs;
    private LinearLayout panel;
    private ProgressBar meterBar;
    private TextView status;
    private Button floatBtn;
    private float dp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("muse", MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        muse = new MuseView(this, true);
        root.addView(muse, new FrameLayout.LayoutParams(-1, -1));

        muse.setZoom(prefs.getFloat("zoom", 1f));
        // két ujjal csippentve nagyítható itt is
        scaleDet = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                setZoom(prefs.getFloat("zoom", 1f) * d.getScaleFactor());
                return true;
            }
        });
        muse.setOnTouchListener((v, e) -> {
            scaleDet.onTouchEvent(e);
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) pinching = false;
            if (e.getPointerCount() > 1 || scaleDet.isInProgress()) { pinching = true; return true; }
            if (e.getActionMasked() == MotionEvent.ACTION_UP && !pinching) {
                if (muse.hitsDragon(e.getX(), e.getY())) muse.tap();
                else togglePanel();
            }
            return true;
        });

        // kis fogaskerék a sarokban
        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(26);
        gear.setTextColor(0x99FFFFFF);
        gear.setPadding((int) (14 * dp), (int) (10 * dp), (int) (14 * dp), (int) (10 * dp));
        gear.setOnClickListener(v -> togglePanel());
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        glp.topMargin = (int) (24 * dp);
        root.addView(gear, glp);

        root.addView(buildPanel(), new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);

        meter = new AudioMeter(level -> {
            muse.setLevel(level);
            if (panel.getVisibility() == View.VISIBLE) meterBar.setProgress((int) (level * 100));
        });
        meter.setSensitivity(sens());

        askPermissions();
    }

    private View buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (18 * dp);
        panel.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6261C4F);
        bg.setCornerRadius(22 * dp);
        bg.setStroke((int) (1.5f * dp), 0x66D8B76A);
        panel.setBackground(bg);
        panel.setVisibility(View.GONE);

        TextView title = text("Muse ✨", 22, 0xFFF3D98B);
        panel.addView(title);

        status = text("", 13, 0xFFE6DDF7);
        panel.addView(status);

        meterBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        meterBar.setMax(100);
        panel.addView(meterBar, new LinearLayout.LayoutParams(-1, (int) (18 * dp)));

        panel.addView(text("Érzékenység (ha nem mozog a szája, húzd jobbra)", 13, 0xFFE6DDF7));
        SeekBar sensBar = new SeekBar(this);
        sensBar.setMax(100);
        sensBar.setProgress(prefs.getInt("sens", 50));
        sensBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) {
                prefs.edit().putInt("sens", v).apply();
                meter.setSensitivity(sens());
            }
        });
        panel.addView(sensBar);

        panel.addView(text("Muse mérete itt (két ujjal csippentve is megy)", 13, 0xFFE6DDF7));
        zoomBar = new SeekBar(this);
        zoomBar.setMax(110); // 50%–160%
        zoomBar.setProgress(Math.round(prefs.getFloat("zoom", 1f) * 100) - 50);
        zoomBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) {
                if (u) setZoom((v + 50) / 100f);
            }
        });
        panel.addView(zoomBar);

        panel.addView(text("Lebegő Muse mérete (a lebegőt két ujjal is nagyíthatod)", 13, 0xFFE6DDF7));
        SeekBar sizeBar = new SeekBar(this);
        int maxDp = (int) (Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels) / dp);
        sizeBar.setMax(Math.max(100, maxDp - 80));
        sizeBar.setProgress(prefs.getInt("size", 150) - 80);
        sizeBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) {
                prefs.edit().putInt("size", v + 80).apply();
            }
        });
        panel.addView(sizeBar);

        floatBtn = new Button(this);
        floatBtn.setAllCaps(false);
        floatBtn.setOnClickListener(v -> toggleFloating());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = (int) (8 * dp);
        panel.addView(floatBtn, blp);

        panel.addView(text("Koppints Musera, és ugrik egyet! A sötét részre koppintva ez a panel eltűnik.", 12, 0xAAE6DDF7));
        return panel;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, (int) (4 * dp), 0, (int) (4 * dp));
        return t;
    }

    private ScaleGestureDetector scaleDet;
    private boolean pinching;
    private SeekBar zoomBar;

    private void setZoom(float z) {
        z = Math.max(0.5f, Math.min(1.6f, z));
        prefs.edit().putFloat("zoom", z).apply();
        muse.setZoom(z);
        if (zoomBar != null) zoomBar.setProgress(Math.round(z * 100) - 50);
    }

    private float sens() { return Math.max(0.1f, prefs.getInt("sens", 50) / 50f); }

    private void togglePanel() {
        panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        refresh();
    }

    private void refresh() {
        floatBtn.setText(OverlayService.running ? "Lebegő Muse leállítása" : "Lebegő Muse indítása (más appok fölött)");
        String err = meter.getError();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.setText("Kell a hangfelvétel-engedély, különben Muse nem hallja, mikor szól a telefon. (A mikrofont nem használja.)");
        } else if (OverlayService.lastError != null) {
            status.setText(OverlayService.lastError);
        } else if (err != null) {
            status.setText("A hangfigyelés nem indult el: " + err);
        } else {
            status.setText("Ez a csík mutatja, mennyi hangot hall Muse. Indíts el valamit, ami szól, és figyeld.");
        }
    }

    private void toggleFloating() {
        if (OverlayService.running) {
            startService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
            floatBtn.postDelayed(this::refresh, 300);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            status.setText("Engedélyezd a „Megjelenítés más appok fölött” kapcsolót Musenak, aztán gyere vissza.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askPermissions();
            return;
        }
        meter.stop(); // egyszerre csak egy hangfigyelő fusson
        startForegroundService(new Intent(this, OverlayService.class));
        floatBtn.postDelayed(() -> { refresh(); moveTaskToBack(true); }, 400);
    }

    private void askPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (!OverlayService.running) meter.start();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        if (!OverlayService.running && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            meter.start();
        }
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        meter.stop();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /** Csak azért, hogy ne kelljen mindhárom metódust kiírni. */
    abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar s) { }
        @Override public void onStopTrackingTouch(SeekBar s) { }
    }
}
