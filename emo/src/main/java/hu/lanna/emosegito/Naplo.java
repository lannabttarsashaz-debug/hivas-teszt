package hu.lanna.emosegito;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Rövid napló, hogy lássuk, mi történt. */
public class Naplo {
    public static synchronized void add(Context c, String s) {
        SharedPreferences p = c.getSharedPreferences("naplo", Context.MODE_PRIVATE);
        String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + s;
        String[] lines = (line + "\n" + p.getString("log", "")).split("\n");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(25, lines.length); i++) b.append(lines[i]).append('\n');
        p.edit().putString("log", b.toString()).apply();
    }

    public static String get(Context c) {
        return c.getSharedPreferences("naplo", Context.MODE_PRIVATE).getString("log", "(még üres)");
    }
}
