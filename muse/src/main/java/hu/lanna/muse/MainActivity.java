package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Az ikon, a widget és a „Táncoló kis sárkány” parancsikon ezt indítja: kiteszi a lebegő sárkányt, és már be is zárul. */
public class MainActivity extends Activity {
    static android.media.AudioFocusRequest R0;
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Kincsek.elokeszit(this);
        if (getIntent().hasExtra("fok")) { // ugy viselkedik, mint egy megszolalo hangasszisztens
            int f = getIntent().getIntExtra("fok", 1);
            android.media.AudioManager am = (android.media.AudioManager) getApplicationContext().getSystemService(AUDIO_SERVICE);
            if (f == 0) { if (R0 != null) am.abandonAudioFocusRequest(R0); } else {
                R0 = new android.media.AudioFocusRequest.Builder(f).setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION).build()).setOnAudioFocusChangeListener(x -> android.util.Log.i("FOKUSZ", "asszisztens kapta: " + x)).build();
                android.util.Log.i("FOKUSZ", "keres " + f + " -> " + am.requestAudioFocus(R0)); }
            finish(); return;
        }
        if (Lebeges.mehet(this)) Lebeges.indit(this, getIntent().getBooleanExtra("dance", false));
        else startActivity(new Intent(this, Beallitasok.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
