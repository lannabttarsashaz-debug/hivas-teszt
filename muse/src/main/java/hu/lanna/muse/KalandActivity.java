package hu.lanna.muse;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.Toast;

/** Az esti kaland sima appként (amikor a lebegő mód ki van kapcsolva). */
public class KalandActivity extends Activity {

    private KalandNezet kaland;
    private long lastBack;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kaland = new KalandNezet(this, this::finish);
        setContentView(kaland.getView());
    }

    /** Egy véletlen vissza-húzás ne zárja be a mesét. */
    @Override
    public void onBackPressed() {
        long now = SystemClock.uptimeMillis();
        if (now - lastBack < 2500) { super.onBackPressed(); return; }
        lastBack = now;
        Toast.makeText(this, "Kilépéshez még egyszer", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        kaland.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        kaland.pause();
    }

    @Override
    protected void onDestroy() {
        kaland.destroy();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
