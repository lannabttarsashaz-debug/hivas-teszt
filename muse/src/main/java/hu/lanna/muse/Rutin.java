package hu.lanna.muse;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Az esti rutin adatai: a szerkeszthető feladatlista (név, ChatGPT megjegyzés, kép),
 * a beállítások és a ma este állása (mikor indult, mi van kész, mi marad ki).
 */
final class Rutin {

    static final int MAX_NEV = 30, MAX_MEGJ = 200, MAX_INDITO = 300;
    static final int MIN_PERC = 5, MAX_PERC = 90;
    private static final long LEJAR_MS = 3 * 60 * 60_000L; // ennyi idő után a félbehagyott este törlődik

    static final String ALAP_INDITO = "Kezdd el most az esti rutint! Te vagy a kis sárkány, és Annával együtt végigcsináljátok "
            + "a lefekvés előtti teendőket. Beszélj röviden és játékosan.";

    static final class Feladat {
        String id, nev = "", megj = "";
        String kep = "alap";     // beépített kép neve, vagy „f:” + a csatolt kép fájlneve
        boolean neha;            // nem minden este: induláskor kell hozzátenni

        Feladat() { id = Long.toString(System.nanoTime(), 36); }

        Feladat(String id, String nev, String megj, boolean neha) {
            this.id = id; this.nev = nev; this.megj = megj; this.kep = id; this.neha = neha;
        }

        String neve() { return nev.trim().isEmpty() ? "névtelen feladat" : nev.trim(); }
    }

    private Rutin() { }

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("rutin", Context.MODE_PRIVATE); }

    // ------------------------------------------------------------ lista

    static List<Feladat> lista(Context c) {
        List<Feladat> l = new ArrayList<>();
        String s = p(c).getString("lista", null);
        if (s != null) {
            try {
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    Feladat f = new Feladat();
                    f.id = o.getString("id");
                    f.nev = o.optString("nev");
                    f.megj = o.optString("megj");
                    f.kep = o.optString("kep", "alap");
                    f.neha = o.optBoolean("neha");
                    l.add(f);
                }
                return l;
            } catch (Exception e) { l.clear(); }
        }
        l.add(new Feladat("fogmosas", "Fogmosás", "Két percig tartson, közben számolj vagy dúdolj.", false));
        l.add(new Feladat("pisiles", "Pisilés", "", false));
        l.add(new Feladat("zuhany", "Zuhanyzás", "", true));
        l.add(new Feladat("vetkozes", "Levetkőzés", "", false));
        l.add(new Feladat("pelus", "Pelus felhúzása", "", false));
        l.add(new Feladat("pizsama", "Pizsama felhúzása", "", false));
        return l;
    }

    static void mentLista(Context c, List<Feladat> l) {
        JSONArray a = new JSONArray();
        try {
            for (Feladat f : l) a.put(new JSONObject().put("id", f.id).put("nev", f.nev).put("megj", f.megj)
                    .put("kep", f.kep).put("neha", f.neha));
        } catch (Exception e) { return; }
        p(c).edit().putString("lista", a.toString()).apply();
    }

    // ------------------------------------------------------------ képek

    static File kepFajl(Context c, String nev) { return new File(new File(c.getFilesDir(), "rutin"), nev); }

    static void torolKep(Context c, String kep) {
        if (kep.startsWith("f:")) kepFajl(c, kep.substring(2)).delete();
    }

    static Bitmap kep(Context c, Feladat f) {
        if (f.kep.startsWith("f:")) {
            Bitmap b = BitmapFactory.decodeFile(kepFajl(c, f.kep.substring(2)).getPath());
            if (b != null) return b;
        }
        int r;
        switch (f.kep) {
            case "fogmosas": r = R.drawable.rutin_fogmosas; break;
            case "pisiles": r = R.drawable.rutin_pisiles; break;
            case "zuhany": r = R.drawable.rutin_zuhany; break;
            case "vetkozes": r = R.drawable.rutin_vetkozes; break;
            case "pelus": r = R.drawable.rutin_pelus; break;
            case "pizsama": r = R.drawable.rutin_pizsama; break;
            default: r = R.drawable.rutin_alap;
        }
        return BitmapFactory.decodeResource(c.getResources(), r);
    }

    // ------------------------------------------------------------ beállítások

    static int perc(Context c) { return p(c).getInt("perc", 20); }
    static void setPerc(Context c, int v) { p(c).edit().putInt("perc", Math.max(MIN_PERC, Math.min(MAX_PERC, v))).apply(); }
    static String indito(Context c) { return p(c).getString("indito", ALAP_INDITO); }
    static void setIndito(Context c, String s) { p(c).edit().putString("indito", s).apply(); }
    static boolean zar(Context c) { return p(c).getBoolean("zar", true); }
    static void setZar(Context c, boolean b) { p(c).edit().putBoolean("zar", b).apply(); }
    static boolean nema(Context c) { return p(c).getBoolean("nema", false); }
    static void setNema(Context c, boolean b) { p(c).edit().putBoolean("nema", b).apply(); }

    // ------------------------------------------------------------ a ma este állása

    static boolean fut(Context c) {
        long t = p(c).getLong("indult", 0), d = System.currentTimeMillis() - t;
        return t > 0 && d >= 0 && d < LEJAR_MS;
    }

    static void indit(Context c) {
        Set<String> k = kimarad(c);
        p(c).edit().putLong("indult", System.currentTimeMillis()).putInt("maPerc", perc(c))
                .putStringSet("kimarad", k).remove("kesz").remove("most").apply();
    }

    static void leallit(Context c) {
        p(c).edit().remove("indult").remove("maPerc").remove("kimarad").remove("kimaradIdo").remove("kesz").remove("most").apply();
    }

    /** Mikor jár le az idő (ezredmásodperc). */
    static long vege(Context c) { return p(c).getLong("indult", 0) + maPerc(c) * 60_000L; }
    static int maPerc(Context c) { return p(c).getInt("maPerc", perc(c)); }

    /** Hátralévő percek felfelé kerekítve; ha letelt, 0 vagy negatív. */
    static int hatra(Context c) { return (int) Math.ceil((vege(c) - System.currentTimeMillis()) / 60_000.0); }

    /** Ami ma kimarad; indulás előtt alapból a „nem minden este” feladatok. */
    static Set<String> kimarad(Context c) {
        SharedPreferences s = p(c);
        boolean friss = System.currentTimeMillis() - s.getLong("kimaradIdo", 0) < LEJAR_MS;
        if (s.contains("kimarad") && (fut(c) || friss)) return new HashSet<>(s.getStringSet("kimarad", new HashSet<>()));
        Set<String> k = new HashSet<>();
        for (Feladat f : lista(c)) if (f.neha) k.add(f.id);
        return k;
    }

    static void valtKimarad(Context c, String id) {
        Set<String> k = kimarad(c);
        if (!k.remove(id)) k.add(id);
        p(c).edit().putStringSet("kimarad", k).putLong("kimaradIdo", System.currentTimeMillis()).apply();
    }

    static Set<String> kesz(Context c) { return new HashSet<>(p(c).getStringSet("kesz", new HashSet<>())); }

    static void setKesz(Context c, String id, boolean on) {
        Set<String> k = kesz(c);
        if (on) k.add(id); else k.remove(id);
        p(c).edit().putStringSet("kesz", k).apply();
    }

    /** Amit épp csinálnak (null = még nem választottak). */
    static String most(Context c) { return p(c).getString("most", null); }
    static void setMost(Context c, String id) { p(c).edit().putString("most", id).apply(); }

    /** A ma esti feladatok, a kimaradók nélkül. */
    static List<Feladat> mai(Context c) {
        List<Feladat> l = new ArrayList<>();
        Set<String> k = kimarad(c);
        for (Feladat f : lista(c)) if (!k.contains(f.id)) l.add(f);
        return l;
    }

    static boolean mindKesz(Context c) {
        List<Feladat> l = mai(c);
        Set<String> k = kesz(c);
        for (Feladat f : l) if (!k.contains(f.id)) return false;
        return !l.isEmpty();
    }

    // ------------------------------------------------------------ szövegek a ChatGPT-nek

    private static String nevek(List<Feladat> l) {
        StringBuilder b = new StringBuilder();
        for (Feladat f : l) b.append(b.length() > 0 ? ", " : "").append(f.neve());
        return b.toString();
    }

    private static List<Feladat> szur(Context c, boolean keszek) {
        List<Feladat> l = new ArrayList<>();
        Set<String> k = kesz(c);
        for (Feladat f : mai(c)) if (k.contains(f.id) == keszek) l.add(f);
        return l;
    }

    static String idoSzoveg(Context c) {
        int m = hatra(c);
        if (m > 0) return m + " perc van hátra a " + maPerc(c) + " percből";
        return m == 0 ? "Letelt a " + maPerc(c) + " perc" : (-m) + " perce letelt a " + maPerc(c) + " perc";
    }

    /** Hogyan terelje az estét a ChatGPT: az idő fogyásával változik. */
    static String terelo(Context c) {
        float r = hatra(c) / (float) Math.max(1, maPerc(c));
        if (r > 0.5f) return "Van idő, nyugodtan és játékosan haladjatok.";
        if (r > 0.25f) return "Finoman tereld a következő teendő felé.";
        if (r > 0) return "Fogy az idő: beszélj röviden, új játékot ne kezdj, csak a hátralévőkre figyeljetek.";
        return "Kedvesen, de gyorsan zárjátok le, ami még hátravan.";
    }

    static String hatravan(Context c) { return nevek(szur(c, false)); }

    /** Az alsó üzenet futás közben. */
    static String uzenet(Context c) {
        if (mindKesz(c)) return "ESTI RUTIN: MINDEN KÉSZ! Dicsérd meg Annát, jár neki az igazi matrica. Utána búcsúzzatok el szépen, jöhet az alvás.";
        String ido = "⏳ " + idoSzoveg(c) + ". " + terelo(c);
        List<Feladat> hatra = szur(c, false), kesz = szur(c, true);
        Feladat most = null;
        for (Feladat f : hatra) if (f.id.equals(most(c))) most = f;
        StringBuilder b = new StringBuilder();
        if (most == null && kesz.isEmpty()) { // most indul: a teljes utasítás
            b.append("ESTI RUTIN INDUL! ").append(indito(c).trim());
            b.append("\nTeendők (a sorrend mindegy): ").append(nevek(hatra)).append(".\n").append(ido);
            return b.toString();
        }
        b.append("ESTI RUTIN. ").append(ido);
        if (most != null) {
            b.append("\nMOST: ").append(most.neve()).append(".");
            if (!most.megj.trim().isEmpty()) b.append(" ").append(most.megj.trim());
            hatra.remove(most);
        } else b.append("\nKérdezd meg Annát, mi legyen a következő.");
        if (!hatra.isEmpty()) b.append("\nMég hátravan (a sorrend mindegy): ").append(nevek(hatra)).append(".");
        if (!kesz.isEmpty()) b.append("\nKész: ").append(nevek(kesz)).append(".");
        return b.toString();
    }
}
