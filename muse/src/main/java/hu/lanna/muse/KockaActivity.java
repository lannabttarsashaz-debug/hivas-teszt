package hu.lanna.muse;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;

/** A Kockakaland nem lebegő változata (ha a lebegő mód ki van kapcsolva). */
public class KockaActivity extends Activity {

    private KockaJatek game;
    private AjandekReteg reteg;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        game = new KockaJatek(this, this::finish);
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.addView(game.getView());
        reteg = new AjandekReteg(this, new AjandekReteg.Gazda() {
            @Override public void ajandekUzenet(String s) { game.ajandekUzenet(s); }
            @Override public void ajandekOrom() { game.ajandekOrom(); }
        });
        f.addView(reteg);
        reteg.setElevation(20 * getResources().getDisplayMetrics().density);
        setContentView(f);
    }

    @Override
    public void onBackPressed() {
        if (!game.back()) super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        game.resume();
        reteg.indul(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        game.pause();
        reteg.megall();
    }

    @Override
    protected void onDestroy() {
        game.destroy();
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
