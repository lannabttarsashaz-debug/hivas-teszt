package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Az app egyetlen képernyője: a sárkány, a hat gomb, és fölöttük legfeljebb EGY réteg (láda, zenedoboz, nagy kép vagy ajándékdoboz).
 * Új réteg nyitása mindig leveszi az előzőt, és minden réteg magától is bezárul, ha egy percig nem nyúlnak hozzá,
 * így semmi nem ragadhat a képernyőn.
 */
public class Kepernyo extends FrameLayout {

    private static final long BEZAR_MS = 60_000, KOVETKEZO_MS = 900, BORITO_MS = 4000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final float dp;
    private final Sarkany sarkany;
    private final ImageView hold, zene, alma, repuloAlma;
    private final FrameLayout ladaA, ladaS, zenedoboz;
    private Runnable dal; // ha szól egy dal, ezzel lehet leállítani; különben null
    private View reteg;
    private Runnable lejarat; // mi történjen, ha a réteghez egy percig nem nyúlnak
    private boolean el;

    public Kepernyo(Context c, boolean alszik) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        sarkany = new Sarkany(c, this::gombok);
        addView(sarkany, new LayoutParams(-1, -1));
        alma = gomb(R.drawable.ik_alma, "Alma", v -> etet());
        hold = gomb(R.drawable.ik_hold, "Alvás", v -> { sarkany.alvasValt(); if (!sarkany.alszik()) kovetkezo(); });
        zene = gomb(R.drawable.ik_zene, "Tánc", v -> { if (dal != null) dalVege(); else sarkany.tancValt(); });
        ladaA = lada(R.drawable.ik_lada_anna, "Anna ajándékai", Kincsek.Lada.ANNA);
        ladaS = lada(R.drawable.ik_lada_sarkany, "Kissárkány ajándékai", Kincsek.Lada.SARKANY);
        zenedoboz = lada(R.drawable.zenedoboz, "Zenedoboz", Kincsek.Lada.ZENE);
        repuloAlma = new ImageView(c);
        repuloAlma.setImageResource(R.drawable.ik_alma);
        repuloAlma.setVisibility(GONE);
        addView(repuloAlma, new LayoutParams(px(58), px(58)));
        for (View v : new View[]{alma, hold, zene, ladaA, ladaS, zenedoboz}) addView(v);
        if (alszik) sarkany.altat();
        gombok();
        potyok();
    }

    // ------------------------------------------------------------ élet

    void indul() { el = true; if (!sarkany.alszik()) Kincsek.figyel(getContext(), this::frissult); }

    void megall() { el = false; Kincsek.nemFigyel(); dalVege(); }

    void megszun() { megall(); h.removeCallbacksAndMessages(null); repuloAlma.animate().cancel(); }

    boolean alszik() { return sarkany.alszik(); }

    void tancolj() { if (sarkany.allapot() != Sarkany.Allapot.TANCOL) sarkany.tancValt(); }

    // ------------------------------------------------------------ gombok

    private int px(float d) { return Math.round(d * dp); }

    private static GradientDrawable kor(boolean be, int vonal) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(be ? 0xFF8E7BE0 : 0x663D2A6B);
        d.setStroke(vonal, be ? 0xFFFFE9A8 : 0x99D8B76A);
        return d;
    }

    private ImageView gomb(int kep, String nev, OnClickListener mit) {
        ImageView i = new ImageView(getContext());
        i.setImageResource(kep);
        i.setBackground(kor(false, px(2)));
        i.setPadding(px(12), px(12), px(12), px(12));
        i.setContentDescription(nev);
        i.setOnClickListener(v -> {
            v.animate().cancel();
            v.setScaleX(0.8f);
            v.setScaleY(0.8f);
            v.animate().scaleX(1).scaleY(1).setDuration(180).start();
            mit.onClick(v);
        });
        return i;
    }

    private FrameLayout lada(int kep, String nev, Kincsek.Lada melyik) {
        FrameLayout f = new FrameLayout(getContext());
        ImageView g = gomb(kep, nev, v -> nyisdLada(melyik));
        if (melyik == Kincsek.Lada.ZENE) g.setPadding(px(6), px(6), px(6), px(6)); // részletes rajz: nagyobb kell belőle
        f.addView(g, new LayoutParams(-1, -1));
        View potty = new View(getContext());
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0xFFFF4F8B);
        d.setStroke(px(2), 0xFFFFFFFF);
        potty.setBackground(d);
        f.addView(potty, new LayoutParams(px(20), px(20), Gravity.TOP | Gravity.END));
        return f;
    }

    /** A hold és a zene gomb mindig a sárkány valódi állapotát mutatja. */
    private void gombok() {
        if (zenedoboz == null) return; // még épül a képernyő
        if (sarkany.alszik()) dalVege();
        hold.setBackground(kor(sarkany.alszik(), px(2)));
        zene.setBackground(kor(dal != null || sarkany.allapot() == Sarkany.Allapot.TANCOL, px(2)));
        setKeepScreenOn(!sarkany.alszik()); // ha alszik, a telefon is elaludhat, és új ajándék sem ébreszti fel
        if (!el) return;
        if (sarkany.alszik()) Kincsek.nemFigyel(); else Kincsek.figyel(getContext(), this::frissult);
    }

    private void potyok() {
        ladaA.getChildAt(1).setVisibility(Kincsek.vanUj(getContext(), Kincsek.Lada.ANNA) ? VISIBLE : GONE);
        ladaS.getChildAt(1).setVisibility(Kincsek.vanUj(getContext(), Kincsek.Lada.SARKANY) ? VISIBLE : GONE);
        zenedoboz.getChildAt(1).setVisibility(Kincsek.vanUj(getContext(), Kincsek.Lada.ZENE) ? VISIBLE : GONE);
    }

    private void tedd(View v, int meret, int gravity, int x, int y) {
        LayoutParams l = new LayoutParams(px(meret), px(meret), gravity);
        l.setMargins(px(x), px(y), px(x), px(y));
        v.setLayoutParams(l);
    }

    @Override
    protected void onSizeChanged(int w, int m, int ow, int om) {
        super.onSizeChanged(w, m, ow, om);
        h.post(() -> elrendez(w, m));
    }

    /** Álló képernyőn a gombok lent egy sorban, fekvőn a két szélen; a sárkány a maradék helyet tölti ki. */
    private void elrendez(int w, int m) {
        int also = 34;
        if (w <= m) {
            int szel = (int) (w / dp), g = Math.min(72, (szel - 48) / 5), koz = Math.min(16, (szel - 5 * g) / 6), bal = (szel - 5 * g - 4 * koz) / 2;
            View[] s = {hold, zene, ladaA, ladaS, zenedoboz};
            for (int i = 0; i < s.length; i++) tedd(s[i], g, Gravity.BOTTOM | Gravity.START, bal + i * (g + koz), also);
            tedd(alma, 64, Gravity.TOP | Gravity.START, 16, 42);
            sarkany.hely(px(60), px(also + g + 14));
        } else {
            int g = Math.min(72, (int) (m / dp - 60) / 3);
            tedd(alma, g, Gravity.TOP | Gravity.START, 24, 30);
            tedd(hold, g, Gravity.CENTER_VERTICAL | Gravity.START, 24, 0);
            tedd(zene, g, Gravity.BOTTOM | Gravity.START, 24, 24);
            tedd(ladaA, g, Gravity.TOP | Gravity.END, 24, 30);
            tedd(ladaS, g, Gravity.CENTER_VERTICAL | Gravity.END, 24, 0);
            tedd(zenedoboz, g, Gravity.BOTTOM | Gravity.END, 24, 24);
            sarkany.hely(px(20), px(16));
        }
        if (reteg instanceof LadaNezet) csukd(); // más méretben újra kell nyitni
    }

    // ------------------------------------------------------------ etetés

    private void etet() {
        if (sarkany.alszik() || sarkany.eszik() || repuloAlma.getVisibility() == VISIBLE) return;
        float[] szaj = sarkany.pont(583, 505);
        float f = px(29);
        repuloAlma.setTranslationX(alma.getX() + alma.getWidth() / 2f - f);
        repuloAlma.setTranslationY(alma.getY() + alma.getHeight() / 2f - f);
        repuloAlma.setVisibility(VISIBLE);
        repuloAlma.animate().translationX(szaj[0] - f).translationY(szaj[1] - f).rotationBy(360).setDuration(650).start();
        h.postDelayed(() -> { repuloAlma.setVisibility(GONE); sarkany.egyel(); }, 650); // akkor is eltűnik, ha az animáció megszakad
    }

    // ------------------------------------------------------------ az egyetlen réteg

    private void nyisd(View v, Runnable haLejar) {
        levesz();
        reteg = v;
        lejarat = haLejar;
        addView(v, new LayoutParams(-1, -1));
        h.postDelayed(lejarat, BEZAR_MS);
    }

    private void levesz() {
        if (lejarat != null) h.removeCallbacks(lejarat);
        lejarat = null;
        if (reteg != null) removeView(reteg);
        reteg = null;
    }

    /** Leveszi a réteget; ha vár még ajándékdoboz, kis szünet után az jön. */
    private void csukd() { levesz(); potyok(); kovetkezo(); }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (lejarat != null) { h.removeCallbacks(lejarat); h.postDelayed(lejarat, BEZAR_MS); } // amíg nyúlnak hozzá, nyitva marad
        return super.dispatchTouchEvent(e);
    }

    private void nyisdLada(Kincsek.Lada melyik) {
        nyisd(new LadaNezet(getContext(), melyik, getWidth(), k -> valaszt(k), this::csukd), this::csukd);
        Kincsek.latta(getContext(), melyik, null);
    }

    private void valaszt(Kincsek.Kincs k) {
        if (k.lada == Kincsek.Lada.ZENE) { csukd(); jatszd(k); return; }
        Bitmap b = Kincsek.kep(getContext(), k, false);
        if (b == null) return;
        if (k.lada == Kincsek.Lada.SARKANY) { // a sajátját a kezébe veszi
            if (sarkany.alszik()) sarkany.alvasValt();
            csukd();
            sarkany.kezbe(b, !k.atlatszo);
        } else nyisd(new NagyKep(getContext(), b, k.atlatszo, false, null, () -> nyisdLada(k.lada)), this::csukd);
    }

    // ------------------------------------------------------------ zenedoboz

    /** Elindítja a dalt, a sárkány pedig táncol rá, amíg szól. */
    private void jatszd(Kincsek.Kincs k) {
        dalVege();
        if (sarkany.alszik()) sarkany.alvasValt();
        if (k.suno.isEmpty()) mp3(k); else suno(k);
        if (dal == null) return;
        sarkany.zene(true);
        h.postDelayed(hivasFigyelo, 1000);
    }

    /** A Suno lejátszója a sárkány mögött van: szól, de nem takar semmit. */
    private void suno(Kincsek.Kincs k) {
        SunoLejatszo[] s = new SunoLejatszo[1];
        try {
            s[0] = new SunoLejatszo(getContext(), k.suno, this::dalVege);
        } catch (RuntimeException e) { return; } // nincs böngészőmotor a telefonon
        addView(s[0], 0, new LayoutParams(-1, -1));
        dal = () -> { removeView(s[0]); s[0].leall(); };
    }

    private void mp3(Kincsek.Kincs k) {
        MediaPlayer m = new MediaPlayer();
        try {
            m.setDataSource(Kincsek.dal(getContext(), k).getPath());
            m.prepare();
        } catch (Exception e) { m.release(); return; }
        m.setOnCompletionListener(x -> dalVege());
        m.setOnErrorListener((x, a, b) -> { dalVege(); return true; });
        m.start();
        dal = m::release;
    }

    /** Vége a dalnak, vagy leállították: a tánc is abbamarad. */
    private void dalVege() {
        if (dal == null) return;
        Runnable leallit = dal;
        dal = null;
        h.removeCallbacks(hivasFigyelo);
        leallit.run();
        sarkany.zene(false);
    }

    /** Ha csörög a telefon vagy hívás van, elhallgat. A ChatGPT beszélgetése nem ilyen, az mehet mellette. */
    private final Runnable hivasFigyelo = new Runnable() {
        @Override public void run() {
            int mod = getContext().getSystemService(AudioManager.class).getMode();
            if (mod == AudioManager.MODE_RINGTONE || mod == AudioManager.MODE_IN_CALL) dalVege();
            else h.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------ új ajándék érkezik

    private void frissult() { potyok(); kovetkezo(); }

    private final Runnable dobozJon = this::doboz;

    private void kovetkezo() { h.removeCallbacks(dobozJon); h.postDelayed(dobozJon, KOVETKEZO_MS); }

    private void doboz() {
        if (!el || reteg != null || sarkany.alszik()) return; // csukd() és az ébresztés újra ránéz
        Kincsek.Kincs k = Kincsek.kovetkezoDoboz(getContext());
        if (k == null) return;
        boolean zene = k.lada == Kincsek.Lada.ZENE;
        Bitmap van = Kincsek.kep(getContext(), k, false), b = van == null && zene ? BitmapFactory.decodeResource(getResources(), R.drawable.ik_zene) : van;
        if (b == null) return;
        boolean[] kibontva = {false};
        NagyKep[] n = new NagyKep[1];
        Runnable ladaba = () -> { // a ládájába repül, aztán a réteg mindenképp lekerül
            FrameLayout cel = zene ? zenedoboz : k.lada == Kincsek.Lada.ANNA ? ladaA : ladaS;
            n[0].repul(cel.getX() + cel.getWidth() / 2f, cel.getY() + cel.getHeight() / 2f);
            h.postDelayed(() -> {
                if (reteg != n[0]) return;
                csukd();
                if (!kibontva[0] || zene) return;
                if (k.lada == Kincsek.Lada.SARKANY) sarkany.kezbe(b, !k.atlatszo); else sarkany.csinald(Mozdulat.KONFETTI);
            }, NagyKep.REPUL_MS);
        };
        n[0] = new NagyKep(getContext(), b, k.atlatszo || van == null, zene, () -> {
            kibontva[0] = true;
            Kincsek.latta(getContext(), k.lada, k.id);
            if (!zene) { hang(R.raw.h_szint); return; }
            jatszd(k); // rögtön szól, a borító pedig kis idő múlva magától a zenedobozba repül, hogy lássák a táncot
            h.postDelayed(ladaba, BORITO_MS);
        }, ladaba);
        nyisd(n[0], ladaba);
        hang(R.raw.h_hoppa);
    }

    private void hang(int res) {
        MediaPlayer m = MediaPlayer.create(getContext(), res);
        if (m == null) return;
        m.setOnCompletionListener(MediaPlayer::release);
        m.start();
    }
}
