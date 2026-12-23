package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

/**
 * A kék, csillagos nézet: a kis sárkány teljes képernyőn.
 * A nézet maga a KekNezet (ugyanaz, mint a lebegő ablakban).
 */
public class MainActivity extends Activity {

    private KekNezet kek;
    private AjandekReteg reteg;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // a törölt mese mentett állása se maradjon a telefonon
        getSharedPreferences("muse", MODE_PRIVATE).edit().remove("kalandOldal").remove("kalandIdo").remove("kalandNema").apply();
        if (startFloating()) return;
        if (android.os.Build.VERSION.SDK_INT >= 28) { // a csillagos ég a kamera melletti sávba is kerüljön
            WindowManager.LayoutParams a = getWindow().getAttributes();
            a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(a);
        }
        kek = new KekNezet(this,
                () -> startActivity(new Intent(this, KockaActivity.class)),
                () -> startActivity(new Intent(this, RutinActivity.class)));
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.addView(kek.getView());
        reteg = new AjandekReteg(this, new AjandekReteg.Gazda() {
            @Override public void ajandekUzenet(String s) { kek.ajandekUzenet(s); }
            @Override public void ajandekOrom() { kek.ajandekOrom(); }
        });
        f.addView(reteg);
        reteg.setElevation(20 * getResources().getDisplayMetrics().density);
        setContentView(f);
        if (getIntent().getBooleanExtra("dance", false)) kek.startDance();
    }

    @Override
    public void onBackPressed() {
        if (kek != null && kek.back()) return;
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (kek != null) kek.destroy();
        super.onDestroy();
    }

    /** A lebegéshez a megjelenítés és az értesítés is kell: az értesítés az egyetlen kijárat. */
    static boolean canFloat(android.content.Context c) {
        return android.provider.Settings.canDrawOverlays(c)
                && c.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
    }

    /**
     * Lebegő mód (alapból be): a kis sárkány a többi app fölé kerül, ez az ablak bezárul.
     * Ha még nincs engedély, a beállítások jönnek. Igaz, ha ez az ablak bezárult.
     */
    private boolean startFloating() {
        if (getIntent().getBooleanExtra("stage", false)) return false; // parancsikonról: sima nézet
        if (!getSharedPreferences("muse", MODE_PRIVATE).getBoolean("lebeg", true)) return false;
        if (!canFloat(this)) {
            startActivity(new Intent(this, SetupActivity.class));
        } else {
            startForegroundService(new Intent(this, OverlayService.class));
        }
        finish();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        if (kek != null) { kek.refresh(); reteg.indul(false); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (reteg != null) reteg.megall();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
