package hu.lanna.muse;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ajándékok: a ChatGPT játék közben megrajzolja és a Drive mappába menti őket, az app innen letölti.
 * A mappát egy Apps Script webcím adja át (a címét a beállításokban kell megadni). A letöltött képek
 * net nélkül is megmaradnak; amit a mappából törölnek, az innen is eltűnik.
 */
final class Ajandek {

    static final String ALAP_KERES = "Kérdezd meg Annától, mit szeretne ajándékba, és rajzold meg! Mentsd a Google Drive-ra, "
            + "a „Cuki emléknaplója” mappán belül az „Ajándékok” mappába, beszédes fájlnévvel. Amíg készül, játsszatok tovább.";
    private static final int MAX = 1100, KICSI = 360;          // a kép és a kincsesládás kis kép leghosszabb oldala
    private static final int SURU_MS = 8_000, RITKA_MS = 60_000; // milyen gyakran nézi a mappát
    private static final long SURUN = 15 * 60_000L;            // nyeremény után ennyi ideig nézi sűrűn
    private static final int EGYSZERRE = 3;                    // egyszerre legfeljebb ennyi új doboz jön, a többi rögtön a ládába kerül

    static final class Kep {
        String id, nev;
        long ido;
        boolean uj;       // még nem bontották ki
        boolean atlatszo; // tárgy átlátszó háttérrel (különben teljes jelenet, keretet kap)
    }

    private Ajandek() { }

    private static final ExecutorService HALO = Executors.newSingleThreadExecutor();
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static Context app;
    private static Runnable figyelo;
    private static boolean megy;
    /** Az utolsó ellenőrzés eredménye a beállításoknak. */
    static volatile String allapot = "";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("ajandek", Context.MODE_PRIVATE); }

    static String cim(Context c) { return p(c).getString("cim", ""); }
    static void setCim(Context c, String s) { p(c).edit().putString("cim", s.trim()).apply(); }
    static String keres(Context c) { return p(c).getString("keres", ALAP_KERES); }
    static void setKeres(Context c, String s) { p(c).edit().putString("keres", s).apply(); }

    // ------------------------------------------------------------ várt ajándékok

    static int var(Context c) { return p(c).getInt("var", 0); }

    static void nyert(Context c) {
        p(c).edit().putInt("var", var(c) + 1).putLong("varIdo", System.currentTimeMillis()).apply();
        ertesit();
        most();
    }

    static void elvet(Context c) { p(c).edit().putInt("var", 0).apply(); }

    // ------------------------------------------------------------ lista

    static synchronized List<Kep> lista(Context c) {
        List<Kep> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("lista", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Kep k = new Kep();
                k.id = o.getString("id"); k.nev = o.optString("nev"); k.ido = o.optLong("ido");
                k.uj = o.optBoolean("uj"); k.atlatszo = o.optBoolean("atl");
                l.add(k);
            }
        } catch (Exception ignored) { }
        return l;
    }

    private static synchronized void ment(Context c, List<Kep> l) throws Exception {
        JSONArray a = new JSONArray();
        for (Kep k : l) a.put(new JSONObject().put("id", k.id).put("nev", k.nev).put("ido", k.ido).put("uj", k.uj).put("atl", k.atlatszo));
        p(c).edit().putString("lista", a.toString()).apply();
    }

    /** A legrégebbi kibontatlan ajándék, vagy null. */
    static Kep kovetkezo(Context c) {
        Kep r = null;
        for (Kep k : lista(c)) if (k.uj && (r == null || k.ido < r.ido)) r = k;
        return r;
    }

    static synchronized void kibontva(Context c, String id) {
        List<Kep> l = lista(c);
        for (Kep k : l) if (k.id.equals(id)) k.uj = false;
        try { ment(c, l); } catch (Exception ignored) { }
        if (var(c) > 0) p(c).edit().putInt("var", var(c) - 1).putLong("varIdo", System.currentTimeMillis()).apply();
    }

    private static File fajl(Context c, String id, boolean kicsi) {
        File d = new File(c.getFilesDir(), "ajandek");
        d.mkdirs();
        return new File(d, id.replaceAll("[^A-Za-z0-9_-]", "") + (kicsi ? "_k" : "") + ".webp");
    }

    static Bitmap kep(Context c, Kep k, boolean kicsi) { return BitmapFactory.decodeFile(fajl(c, k.id, kicsi).getPath()); }

    // ------------------------------------------------------------ figyelés

    /** Amíg a kék nézet vagy a játék látszik; egyszerre egy figyelő van. */
    static void figyel(Context c, Runnable valtozas) {
        app = c.getApplicationContext();
        figyelo = valtozas;
        most();
    }

    static void leall(Runnable valtozas) {
        if (figyelo != valtozas) return;
        figyelo = null;
        UI.removeCallbacks(KOR);
    }

    private static void ertesit() { if (figyelo != null) figyelo.run(); }

    private static void most() { UI.removeCallbacks(KOR); UI.post(KOR); }

    private static final Runnable KOR = new Runnable() {
        @Override public void run() {
            UI.removeCallbacks(this);
            if (figyelo == null || app == null) return;
            if (!megy && !cim(app).isEmpty()) szinkron(app, null);
            boolean suru = var(app) > 0 && System.currentTimeMillis() - p(app).getLong("varIdo", 0) < SURUN;
            UI.postDelayed(this, suru ? SURU_MS : RITKA_MS);
        }
    };

    /** Megnézi a mappát, letölti az újakat. A kesz a felületi szálon fut le. */
    static void szinkron(Context c0, Runnable kesz) {
        Context c = c0.getApplicationContext();
        megy = true;
        HALO.execute(() -> {
            boolean valtozott = false;
            try { valtozott = letolt(c); }
            catch (Exception e) { allapot = "Nem sikerült: " + (e.getMessage() == null ? "nincs internet?" : e.getMessage()); }
            final boolean v = valtozott;
            UI.post(() -> {
                megy = false;
                if (v) ertesit();
                if (kesz != null) kesz.run();
            });
        });
    }

    private static boolean letolt(Context c) throws Exception {
        String cim = cim(c);
        if (cim.isEmpty()) throw new Exception("nincs megadva a webcím");
        JSONArray a = json(cim + "?lista=1").getJSONArray("kepek");
        List<Kep> uj = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Kep k = new Kep();
            k.id = o.getString("id"); k.nev = o.optString("nev", "ajándék"); k.ido = o.optLong("ido");
            uj.add(k);
        }
        boolean valtozott = false;
        int hibas = 0;
        for (int i = 0; i < uj.size(); i++) { // legfrissebb elöl
            Kep k = uj.get(i);
            boolean megvan = false;
            for (Kep r : lista(c)) if (r.id.equals(k.id)) megvan = true;
            if (megvan) continue;
            try {
                byte[] b = Base64.decode(json(cim + "?kep=" + URLEncoder.encode(k.id, "UTF-8")).getString("adat"), Base64.DEFAULT);
                Bitmap nagy = kicsinyit(dekod(b), MAX);
                k.atlatszo = atlatszo(nagy);
                ir(fajl(c, k.id, false), nagy);
                ir(fajl(c, k.id, true), kicsinyit(nagy, KICSI));
                k.uj = i < EGYSZERRE;
                hozzaad(c, k);
                valtozott = true;
                UI.post(Ajandek::ertesit); // ne várjon a többire
            } catch (Exception e) { hibas++; }
        }
        valtozott |= egyeztet(c, uj);
        allapot = "Összekötve ✓ " + uj.size() + " kép van a mappában." + (hibas > 0 ? " Ebből " + hibas + " most nem jött le, később újra próbálja." : "");
        return valtozott;
    }

    private static synchronized void hozzaad(Context c, Kep k) throws Exception {
        List<Kep> l = lista(c);
        l.add(k);
        ment(c, l);
    }

    /** Átnevezések átvezetése, és ami a mappából kikerült, törlődik innen is. */
    private static synchronized boolean egyeztet(Context c, List<Kep> mappa) throws Exception {
        List<Kep> l = lista(c), marad = new ArrayList<>();
        boolean v = false;
        for (Kep k : l) {
            Kep m = null;
            for (Kep x : mappa) if (x.id.equals(k.id)) m = x;
            if (m == null) { fajl(c, k.id, false).delete(); fajl(c, k.id, true).delete(); v = true; continue; }
            if (!m.nev.equals(k.nev)) { k.nev = m.nev; v = true; }
            marad.add(k);
        }
        if (v) ment(c, marad);
        return v;
    }

    private static JSONObject json(String u) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(15_000);
        h.setReadTimeout(60_000);
        try {
            if (h.getResponseCode() != 200) throw new Exception("a webcím hibát adott (" + h.getResponseCode() + ")");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream i = h.getInputStream()) {
                byte[] b = new byte[16384];
                for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            }
            String s = o.toString("UTF-8").trim();
            if (!s.startsWith("{")) throw new Exception("a webcím nem az ajándékos script, vagy nem „Bárki” hozzáféréssel lett közzétéve");
            JSONObject r = new JSONObject(s);
            if (r.has("hiba")) throw new Exception(r.getString("hiba"));
            return r;
        } finally { h.disconnect(); }
    }

    // ------------------------------------------------------------ képek

    private static Bitmap dekod(byte[] b) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / (MAX * 2));
        o.inJustDecodeBounds = false;
        Bitmap r = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (r == null) throw new Exception("nem kép");
        return r;
    }

    private static Bitmap kicsinyit(Bitmap b, int max) {
        float s = max / (float) Math.max(b.getWidth(), b.getHeight());
        if (s >= 1) return b;
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
    }

    private static boolean atlatszo(Bitmap b) {
        if (!b.hasAlpha()) return false;
        int w = b.getWidth() - 1, h = b.getHeight() - 1, n = 0;
        int[][] pt = {{2, 2}, {w - 2, 2}, {2, h - 2}, {w - 2, h - 2}};
        for (int[] q : pt) if ((b.getPixel(Math.max(0, Math.min(w, q[0])), Math.max(0, Math.min(h, q[1]))) >>> 24) < 40) n++;
        return n >= 3;
    }

    @SuppressWarnings("deprecation")
    private static void ir(File f, Bitmap b) throws Exception {
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.WEBP, 90, o); }
    }
}
