package hu.lanna.muse;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Az ikon, a widget és a „Táncoló kis sárkány” parancsikon ezt indítja: kiteszi a lebegő sárkányt, és már be is zárul. */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Kincsek.elokeszit(this);
        if (Lebeges.mehet(this)) Lebeges.indit(this, getIntent().getBooleanExtra("dance", false));
        else startActivity(new Intent(this, Beallitasok.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
