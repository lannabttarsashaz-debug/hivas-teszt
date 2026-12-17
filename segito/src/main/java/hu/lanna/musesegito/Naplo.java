package hu.lanna.musesegito;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Rövid napló az utolsó próbálkozásokról, hogy lássuk, hol akad el. */
public class Naplo {
    static void add(Context c, String s) {
        SharedPreferences p = c.getSharedPreferences("naplo", Context.MODE_PRIVATE);
        String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + s;
        String old = p.getString("log", "");
        String all = line + "\n" + old;
        String[] lines = all.split("\n");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(20, lines.length); i++) b.append(lines[i]).append('\n');
        p.edit().putString("log", b.toString()).apply();
    }

    static String get(Context c) {
        return c.getSharedPreferences("naplo", Context.MODE_PRIVATE).getString("log", "(még üres)");
    }
}
