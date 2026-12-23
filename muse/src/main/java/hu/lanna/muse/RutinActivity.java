package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.Toast;

/** Az esti rutin sima appként (amikor a lebegő mód ki van kapcsolva). */
public class RutinActivity extends Activity {

    private RutinNezet rutin;
    private long lastBack;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        rutin = new RutinNezet(this, this::finish,
                () -> startActivity(new Intent(this, RutinSzerkeszto.class)), () -> { });
        setContentView(rutin.getView());
    }

    /** Egy véletlen vissza-húzás ne zárja be a rutint. */
    @Override
    public void onBackPressed() {
        if (rutin.back()) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastBack < 2500) { super.onBackPressed(); return; }
        lastBack = now;
        Toast.makeText(this, "Kilépéshez még egyszer", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        rutin.refresh();
        rutin.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        rutin.pause();
    }

    @Override
    protected void onDestroy() {
        rutin.destroy();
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
