package hu.lanna.emlekezteto;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Beállítások, kivétellista és napló tárolása. */
public class Store {

    public static class Kivetel {
        public final String nev;
        public final String szam;
        Kivetel(String nev, String szam) { this.nev = nev; this.szam = szam; }
    }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("beallitasok", Context.MODE_PRIVATE);
    }

    // ---- figyelés be/ki ----
    public static boolean enabled(Context c) { return p(c).getBoolean("enabled", true); }
    public static void setEnabled(Context c, boolean v) { p(c).edit().putBoolean("enabled", v).apply(); }

    // ---- létre nem jött hívások kihagyása ----
    public static boolean skipUnconnected(Context c) { return p(c).getBoolean("skipUnconnected", true); }
    public static void setSkipUnconnected(Context c, boolean v) { p(c).edit().putBoolean("skipUnconnected", v).apply(); }

    // ---- hívásállapot (a fogadó két hívás között "elfelejt" mindent, ezért itt tároljuk) ----
    public static String lastState(Context c) { return p(c).getString("lastState", "IDLE"); }
    public static long offhookTime(Context c) { return p(c).getLong("offhookTime", 0); }
    public static void setState(Context c, String state, long offhook) {
        SharedPreferences.Editor e = p(c).edit().putString("lastState", state);
        if (offhook > 0) e.putLong("offhookTime", offhook);
        e.apply();
    }

    // ---- kivétellista ----
    public static List<Kivetel> kivetelek(Context c) {
        List<Kivetel> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("kivetelek", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new Kivetel(o.optString("nev"), o.optString("szam")));
            }
        } catch (Exception ignored) { }
        return list;
    }

    private static void saveKivetelek(Context c, List<Kivetel> list) {
        JSONArray a = new JSONArray();
        try {
            for (Kivetel k : list) a.put(new JSONObject().put("nev", k.nev).put("szam", k.szam));
        } catch (Exception ignored) { }
        p(c).edit().putString("kivetelek", a.toString()).apply();
    }

    public static void addKivetel(Context c, String nev, String szam) {
        List<Kivetel> list = kivetelek(c);
        for (Kivetel k : list) if (sameNumber(k.szam, szam)) return; // már rajta van
        list.add(new Kivetel(nev, szam));
        saveKivetelek(c, list);
    }

    public static void removeKivetel(Context c, int index) {
        List<Kivetel> list = kivetelek(c);
        if (index >= 0 && index < list.size()) list.remove(index);
        saveKivetelek(c, list);
    }

    /** Visszaadja a kivétel nevét, ha a szám a listán van, különben null. */
    public static String kivetelNev(Context c, String szam) {
        if (szam == null || digits(szam).isEmpty()) return null;
        for (Kivetel k : kivetelek(c)) if (sameNumber(k.szam, szam)) return k.nev;
        return null;
    }

    /**
     * Két telefonszám egyezik-e. Az utolsó 9 számjegyet hasonlítja, így a
     * +36 30 123 4567 és a 06 30 123 4567 is egyezik (vezetékesnél is működik).
     */
    public static boolean sameNumber(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        int n = Math.min(9, Math.min(x.length(), y.length()));
        return x.substring(x.length() - n).equals(y.substring(y.length() - n));
    }

    static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    // ---- napló (utolsó 15 esemény) ----
    public static void log(Context c, String sor) {
        try {
            JSONArray a = new JSONArray(p(c).getString("naplo", "[]"));
            JSONArray b = new JSONArray();
            b.put(sor);
            for (int i = 0; i < a.length() && i < 14; i++) b.put(a.getString(i));
            p(c).edit().putString("naplo", b.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static List<String> naplo(Context c) {
        List<String> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("naplo", "[]"));
            for (int i = 0; i < a.length(); i++) list.add(a.getString(i));
        } catch (Exception ignored) { }
        return list;
    }
}
