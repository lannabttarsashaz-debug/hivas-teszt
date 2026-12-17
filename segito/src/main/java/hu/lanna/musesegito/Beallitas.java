package hu.lanna.musesegito;

import android.content.Context;
import android.content.SharedPreferences;

/** A segítő beállításai: leálljon-e a hangmód, ha Muse elbújik, és van-e időkorlát. */
public class Beallitas {
    private static SharedPreferences p(Context c) { return c.getSharedPreferences("beallitas", Context.MODE_PRIVATE); }

    static boolean stopWithMuse(Context c) { return p(c).getBoolean("stopWithMuse", true); }
    static void setStopWithMuse(Context c, boolean v) { p(c).edit().putBoolean("stopWithMuse", v).apply(); }

    /** 0 = nincs időkorlát. */
    static int limitMinutes(Context c) { return p(c).getInt("limit", 0); }
    static void setLimitMinutes(Context c, int v) { p(c).edit().putInt("limit", v).apply(); }
}
