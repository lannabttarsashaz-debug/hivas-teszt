package hu.lanna.muse;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A két kincsesláda és a zenedoboz tartalma. A ChatGPT a Drive három mappájába ment, egy Apps Script webcím adja át a fájlokat.
 * A letöltött képek és dalok net nélkül is megvannak; amit a Drive-ból törölnek, az innen is eltűnik.
 * Nincs „várt ajándék”: doboz csak akkor jön, ha a kép már itt van a telefonon.
 */
final class Kincsek {

    enum Lada { ANNA, SARKANY, ZENE }

    static final class Kincs {
        String id, nev;
        long ido;
        Lada lada;
        boolean uj;       // még nem látták a ládában: pötty jelzi
        String suno = ""; // dalnál: ha nem MP3, hanem Suno-link, akkor a dal azonosítója
        boolean atlatszo; // tárgy átlátszó háttérrel (különben teljes kép, keretet kap)
    }

    private static final int NAGY = 1100, KICSI = 360;
    private static final long SZUNET = 15_000;  // ennyi időnként nézi meg a mappákat, amíg a sárkány ébren látszik
    private static final int DOBOZ_MAX = 3;     // egyszerre legfeljebb ennyi doboz jön, a többi rögtön a ládába kerül
    private static final int BORITO_MAX = 40;   // ennyi próbálkozás után nem keresi tovább a hiányzó borítóképeket
    private static final int PROBA_MAX = 3;     // egy hibás képet ennyiszer próbál letölteni

    private Kincsek() { }

    private static final ExecutorService HALO = Executors.newSingleThreadExecutor();
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<String> DOBOZOK = new ArrayDeque<>(); // kibontásra váró képek; csak a memóriában, így nem ragadhat be
    private static final Map<String, Integer> HIBAK = new HashMap<>();
    private static Context app;
    private static Runnable figyelo;
    private static int boritoProba;
    private static boolean megy;
    private static String allapot = "";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("sarkany", Context.MODE_PRIVATE); }

    /** Első indításkor a régi app minden maradékát kitakarítja; csak a beírt webcímet viszi át. */
    static void elokeszit(Context c) {
        if (p(c).contains("cim")) return;
        String cim = c.getSharedPreferences("ajandek", Context.MODE_PRIVATE).getString("cim", "");
        p(c).edit().putString("cim", cim).commit();
        for (String s : new String[]{"muse", "kocka", "gyujtes", "rutin", "ajandek"}) c.deleteSharedPreferences(s);
        for (String s : new String[]{"ajandek", "rutin"}) {
            File d = new File(c.getFilesDir(), s);
            File[] l = d.listFiles();
            if (l != null) for (File f : l) f.delete();
            d.delete();
        }
    }

    // ------------------------------------------------------------ webcím

    static String cim(Context c) { return p(c).getString("cim", ""); }

    /** Kiszedi a beillesztett szövegből a webcímet; hamis, ha nincs benne jó cím. */
    static boolean setCim(Context c, String s) {
        Matcher m = Pattern.compile("https://script\\.google\\.com/\\S+?/exec").matcher(s);
        if (!m.find()) return false;
        p(c).edit().putString("cim", m.group()).apply();
        return true;
    }

    static String allapot(Context c) { return cim(c).isEmpty() ? "Még nincs összekötve a Drive-val." : allapot.isEmpty() ? "A webcím megvan, még nem próbáltam ki." : allapot; }

    // ------------------------------------------------------------ lista

    private static synchronized List<Kincs> mind(Context c) {
        List<Kincs> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("lista", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Kincs k = new Kincs();
                k.id = o.getString("id"); k.nev = o.optString("nev"); k.ido = o.optLong("ido");
                k.lada = o.has("lada") ? Lada.valueOf(o.getString("lada")) : o.optBoolean("sarkanye") ? Lada.SARKANY : Lada.ANNA; // a „sarkanye” a 30-as verzióé
                k.uj = o.optBoolean("uj"); k.atlatszo = o.optBoolean("atl"); k.suno = o.optString("suno");
                l.add(k);
            }
        } catch (Exception e) { l.clear(); }
        return l;
    }

    private static synchronized void ment(Context c, List<Kincs> l) {
        JSONArray a = new JSONArray();
        try {
            for (Kincs k : l) a.put(new JSONObject().put("id", k.id).put("nev", k.nev).put("ido", k.ido)
                    .put("lada", k.lada.name()).put("uj", k.uj).put("atl", k.atlatszo).put("suno", k.suno));
        } catch (Exception e) { return; }
        p(c).edit().putString("lista", a.toString()).apply();
    }

    /** Egy láda kincsei, a legújabb elöl. */
    static List<Kincs> lada(Context c, Lada melyik) {
        List<Kincs> l = new ArrayList<>();
        for (Kincs k : mind(c)) if (k.lada == melyik) l.add(k);
        Collections.sort(l, (a, b) -> Long.compare(b.ido, a.ido));
        return l;
    }

    static boolean vanUj(Context c, Lada melyik) {
        for (Kincs k : mind(c)) if (k.lada == melyik && k.uj) return true;
        return false;
    }

    /** Megnézték: az egész láda (id == null), vagy csak egy kép. */
    static synchronized void latta(Context c, Lada melyik, String id) {
        List<Kincs> l = mind(c);
        for (Kincs k : l) if (id == null ? k.lada == melyik : k.id.equals(id)) k.uj = false;
        ment(c, l);
    }

    /** A következő kibontásra váró kép, vagy null. Ezzel ki is kerül a sorból. */
    static Kincs kovetkezoDoboz(Context c) {
        while (!DOBOZOK.isEmpty()) {
            String id = DOBOZOK.poll();
            for (Kincs k : mind(c)) if (k.id.equals(id)) return k;
        }
        return null;
    }

    private static File fajl(Context c, String id, boolean kicsi) {
        File d = new File(c.getFilesDir(), "kincsek");
        d.mkdirs();
        return new File(d, id.replaceAll("[^A-Za-z0-9_-]", "") + (kicsi ? "_k" : "") + ".webp");
    }

    static File dal(Context c, Kincs k) { return new File(fajl(c, k.id, false).getPath().replace(".webp", ".mp3")); }

    /** Dalnál a borítóképe; null, ha nincs neki. */
    static Bitmap kep(Context c, Kincs k, boolean kicsi) {
        Bitmap b = BitmapFactory.decodeFile(fajl(c, k.id, kicsi).getPath());
        return b == null && !kicsi && k.lada == Lada.ZENE ? kep(c, k, true) : b; // a 31-es verzió dalainak csak kicsi borítója van
    }

    // ------------------------------------------------------------ figyelés

    static void figyel(Context c, Runnable valtozas) {
        app = c.getApplicationContext();
        figyelo = valtozas;
        UI.removeCallbacks(KOR);
        UI.post(KOR);
    }

    static void nemFigyel() { figyelo = null; UI.removeCallbacks(KOR); }

    private static final Runnable KOR = new Runnable() {
        @Override public void run() {
            if (figyelo == null) return;
            if (!megy && !cim(app).isEmpty()) szinkron(app, null);
            UI.postDelayed(this, SZUNET);
        }
    };

    /** Megnézi a mappákat és letölti az újakat. A kesz a felületi szálon fut le. */
    static void szinkron(Context c0, Runnable kesz) {
        Context c = c0.getApplicationContext();
        megy = true;
        HALO.execute(() -> {
            try { letolt(c); }
            catch (java.io.IOException e) { allapot = "Most nem érem el a Drive-ot (nincs internet?)."; }
            catch (Exception e) { allapot = "Nem sikerült: " + e.getMessage(); }
            UI.post(() -> {
                megy = false;
                if (figyelo != null) figyelo.run();
                if (kesz != null) kesz.run();
            });
        });
    }

    private static void letolt(Context c) throws Exception {
        String cim = cim(c);
        if (cim.isEmpty()) return;
        JSONObject v = json(cim + "?lista=1");
        JSONArray a = v.getJSONArray("kepek"), z = v.optJSONArray("zenek");
        int zene = z == null ? 0 : z.length();
        for (int i = 0; i < zene; i++) a.put(z.getJSONObject(i).put("lada", "zene"));
        boolean elso = !p(c).getBoolean("volt", false); // az első összekötéskor a régiek egyből a ládába kerülnek
        List<Kincs> drive = new ArrayList<>(), ujak = new ArrayList<>();
        int anna = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Kincs k = new Kincs();
            k.id = o.getString("id"); k.nev = o.optString("nev"); k.ido = o.optLong("ido");
            String l = o.optString("lada");
            k.lada = "zene".equals(l) ? Lada.ZENE : "sarkany".equals(l) ? Lada.SARKANY : Lada.ANNA;
            if (k.lada == Lada.ANNA) anna++;
            drive.add(k);
        }
        egyeztet(c, drive);
        for (Kincs k : drive) {
            boolean megvan = false;
            Integer h = HIBAK.get(k.id);
            for (Kincs r : mind(c)) {
                if (!r.id.equals(k.id)) continue;
                megvan = true;
                if (r.suno.isEmpty() || fajl(c, r.id, true).exists() || boritoProba >= BORITO_MAX) continue; // a friss dal borítója később is elkészülhet
                boritoProba++;
                sunoBorito(c, r);
            }
            if (megvan || h != null && h >= PROBA_MAX) continue;
            try {
                byte[] adat = Base64.decode(json(cim + "?kep=" + URLEncoder.encode(k.id, "UTF-8")).getString("adat"), Base64.DEFAULT);
                k.uj = true;
                if (k.lada == Lada.ZENE) {
                    dalMent(c, k, adat);
                    hozzaad(c, k);
                    ujak.add(k);
                    continue;
                }
                Bitmap b = kicsinyit(dekod(adat), NAGY);
                k.atlatszo = atlatszo(b);
                ir(fajl(c, k.id, false), b);
                ir(fajl(c, k.id, true), kicsinyit(b, KICSI));
                hozzaad(c, k);
                ujak.add(k);
            } catch (Exception | OutOfMemoryError e) { HIBAK.put(k.id, h == null ? 1 : h + 1); }
        }
        if (elso) p(c).edit().putBoolean("volt", true).apply();
        else if (!ujak.isEmpty()) {
            Collections.sort(ujak, (x, y) -> Long.compare(x.ido, y.ido));
            List<Kincs> d = ujak.subList(Math.max(0, ujak.size() - DOBOZ_MAX), ujak.size());
            UI.post(() -> { for (Kincs k : d) DOBOZOK.add(k.id); });
        }
        allapot = "Összekötve ✓ Anna ládája: " + anna + " kép, a Kissárkányé: " + (a.length() - anna - zene) + " kép, zenedoboz: " + zene + " dal."
                + (v.optInt("verzio") < 4 ? "\nA Suno-linkekhez frissíteni kell a scriptet." : "")
                + (HIBAK.isEmpty() ? "" : "\n" + HIBAK.size() + " fájlt nem sikerült letölteni.");
    }

    private static synchronized void hozzaad(Context c, Kincs k) {
        List<Kincs> l = mind(c);
        l.add(k);
        ment(c, l);
    }

    /** Átnevezés és másik mappába tétel átvezetése; ami a Drive-ból kikerült, innen is törlődik. */
    private static synchronized void egyeztet(Context c, List<Kincs> drive) {
        List<Kincs> marad = new ArrayList<>();
        for (Kincs k : mind(c)) {
            Kincs d = null;
            for (Kincs x : drive) if (x.id.equals(k.id)) d = x;
            if (d == null) { fajl(c, k.id, false).delete(); fajl(c, k.id, true).delete(); dal(c, k).delete(); continue; }
            k.nev = d.nev;
            k.lada = d.lada;
            marad.add(k);
        }
        ment(c, marad);
    }

    private static JSONObject json(String u) throws Exception {
        String s = new String(letoltes(u), "UTF-8").trim();
        if (!s.startsWith("{")) throw new IllegalStateException("a webcím nem az ajándékos script, vagy a hozzáférés nem „Bárki”.");
        JSONObject r = new JSONObject(s);
        if (r.has("hiba")) throw new IllegalStateException(r.getString("hiba"));
        return r;
    }

    private static byte[] letoltes(String u) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(15_000);
        h.setReadTimeout(60_000);
        try {
            if (h.getResponseCode() != 200) throw new IllegalStateException("a webcím hibát adott (" + h.getResponseCode() + ").");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream i = h.getInputStream()) {
                byte[] b = new byte[16384];
                for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            }
            return o.toByteArray();
        } finally { h.disconnect(); }
    }

    // ------------------------------------------------------------ képek, dalok

    /** A Suno saját címei; a dalt a hivatalos beágyazható lejátszója játssza le. */
    static final String SUNO = "http://10.0.2.2:8000/embed/";
    private static final String SUNO_KEP = "http://10.0.2.2:8000/image_";
    private static final Pattern SUNO_LINK = Pattern.compile("suno\\.com/(?:song|embed)/([0-9a-fA-F-]{36})");

    private static void sunoBorito(Context c, Kincs k) {
        try { borito(c, k, letoltes(SUNO_KEP + k.suno + ".jpeg")); }
        catch (Exception e) { /* nincs még kész: hangjegyes lapot kap, és később újra próbálja */ }
    }

    private static void borito(Context c, Kincs k, byte[] adat) throws Exception {
        Bitmap b = kicsinyit(dekod(adat), NAGY);
        ir(fajl(c, k.id, false), b);
        ir(fajl(c, k.id, true), kicsinyit(b, KICSI));
    }

    /** Elteszi a dalt, és kiveszi belőle a borítóképet, amit a Suno az MP3-ba tesz. */
    private static void dalMent(Context c, Kincs k, byte[] adat) throws Exception {
        if (adat.length < 20_000) { // szövegfájl egy Suno-linkkel
            Matcher m = SUNO_LINK.matcher(new String(adat, "UTF-8"));
            if (!m.find()) throw new IllegalStateException("nincs benne Suno-link");
            k.suno = m.group(1);
            sunoBorito(c, k);
            return;
        }
        File f = dal(c, k);
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(adat); }
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getPath());
            byte[] b = r.getEmbeddedPicture();
            if (b != null) borito(c, k, b);
        } catch (RuntimeException e) { // borító nélkül is lejátszható: hangjegyes lapot kap
        } finally { r.release(); }
    }

    private static Bitmap dekod(byte[] b) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / (NAGY * 2));
        o.inJustDecodeBounds = false;
        Bitmap r = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (r == null) throw new IllegalStateException("nem kép");
        return r;
    }

    private static Bitmap kicsinyit(Bitmap b, int max) {
        float s = max / (float) Math.max(b.getWidth(), b.getHeight());
        return s >= 1 ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
    }

    /** Átlátszó hátterű, ha legalább három sarka átlátszó. */
    private static boolean atlatszo(Bitmap b) {
        int x = b.getWidth() - 1, y = b.getHeight() - 1, n = 0;
        for (int s : new int[]{b.getPixel(0, 0), b.getPixel(x, 0), b.getPixel(0, y), b.getPixel(x, y)}) if (s >>> 24 < 40) n++;
        return n >= 3;
    }

    @SuppressWarnings("deprecation")
    private static void ir(File f, Bitmap b) throws Exception {
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.WEBP, 90, o); }
    }
}
