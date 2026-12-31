package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

import static hu.lanna.muse.Mat.*;

/**
 * A kis sárkány a csillagos ég előtt. Egyszerre mindig pontosan egy állapotban van (ébren, alszik, szundít, táncol),
 * és ébren legfeljebb egy mozdulatot csinál. Minden mozdulat magától véget ér.
 */
public class Sarkany extends View {

    enum Allapot { EBREN, ALSZIK, SZUNDI, TANCOL }

    enum Poz {
        ALAP(R.drawable.muse_body), INTEGET(R.drawable.muse_wave), VIDAM(R.drawable.muse_happy), ESZIK(R.drawable.muse_eat), ALVO(R.drawable.muse_sleep);
        final int kep;
        Poz(int kep) { this.kep = kep; }
    }

    // a sárkány tényleges területe az 1024×1024-es képen
    private static final float BAL = 60, FENT = 55, JOBB = 962, LENT = 1000, SZEL = JOBB - BAL, MAG = LENT - FENT;
    private static final long SZUNDI_UTAN = 4 * 60_000, ATTUNES = 260, TANC_VEGE = 450, ESZIK_MS = 2600;
    private static final long TART_MS = 2 * 60_000; // ennyi idő után leteszi, ami a kezében van

    private final Bitmap[] poz = new Bitmap[Poz.values().length], szaj = new Bitmap[4];
    private final Bitmap pislogas, szarnyB, szarnyJ;
    private final Paint kep = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), eg = new Paint(), csillag = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Effektek fx = new Effektek();
    private final Random rnd = new Random();
    private final Runnable valtozott;
    private final float dp;
    private final long kezdet = SystemClock.uptimeMillis();
    private final float[][] egbolt = new float[55][5];

    private Allapot allapot = Allapot.EBREN;
    private long allapotOta = kezdet, szundiVege, tancVege;
    private Mozdulat mozdulat, elozoMozdulat;
    private long mozdulatOta;
    private Poz most = Poz.ALAP, elobb = Poz.ALAP;
    private long pozOta = kezdet - 1000, pozVege;
    private long erintve = kezdet, utolsoKoppintas, kovMagatol = kezdet + 20_000, kovPislogas = kezdet + 1500, pislogVege, kovSzarny = kezdet + 4000, szarnyOta = -1;

    private boolean zeneSzol; // amíg szól egy dal, minden közbejövő mozdulat után visszatér a tánchoz

    private Bitmap kezben;
    private boolean kezbenKeret;
    private long kezbenVege;
    private final RectF kezbenHely = new RectF();

    // a sárkánynak jutó hely a nézeten belül
    private int felso, also;

    /** valtozott: az állapot (alszik, táncol) megváltozott, a gombok igazodjanak hozzá. */
    public Sarkany(Context c, Runnable valtozott) {
        super(c);
        this.valtozott = valtozott;
        dp = c.getResources().getDisplayMetrics().density;
        for (Poz p : Poz.values()) poz[p.ordinal()] = tolt(p.kep);
        int[] s = {R.drawable.muse_mouth0, R.drawable.muse_mouth1, R.drawable.muse_mouth2, R.drawable.muse_mouth3};
        for (int i = 0; i < 4; i++) szaj[i] = tolt(s[i]);
        pislogas = tolt(R.drawable.muse_blink);
        szarnyB = tolt(R.drawable.muse_wing_l);
        szarnyJ = tolt(R.drawable.muse_wing_r);
        csillag.setColor(0xFFFFF4D6);
        Random r = new Random(7);
        for (float[] e : egbolt) {
            e[0] = r.nextFloat(); e[1] = r.nextFloat() * 0.9f; e[2] = 0.8f + r.nextFloat() * 2.2f; e[3] = r.nextFloat() * 6.28f; e[4] = 0.6f + r.nextFloat() * 1.8f;
        }
    }

    private Bitmap tolt(int res) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        return BitmapFactory.decodeResource(getResources(), res, o);
    }

    // ------------------------------------------------------------ mit csináljon

    Allapot allapot() { return allapot; }

    boolean alszik() { return allapot == Allapot.ALSZIK; }

    private void valt(Allapot a) {
        if (a == allapot) return;
        allapot = a;
        allapotOta = SystemClock.uptimeMillis();
        tancVege = 0;
        mozdulat = null;
        erintve = allapotOta;
        valtozott.run();
        invalidate();
    }

    /** Hold gomb. */
    void alvasValt() {
        if (alszik()) { valt(Allapot.EBREN); poz(Poz.INTEGET, 1600); szarnycsapas(); }
        else altat();
    }

    void altat() {
        letesz();
        valt(Allapot.ALSZIK);
        poz(Poz.ALVO, 0);
    }

    /** Zene gomb. */
    void tancValt() {
        if (allapot == Allapot.TANCOL) {
            if (tancVege == 0) tancVege = SystemClock.uptimeMillis() + TANC_VEGE; // szépen abbahagyja
            return;
        }
        valt(Allapot.TANCOL);
        poz(Poz.ALAP, 0);
    }

    /** Elindult vagy véget ért egy dal: táncol, amíg szól. */
    void zene(boolean szol) {
        zeneSzol = szol;
        if (szol) {
            valt(Allapot.TANCOL);
            tancVege = 0;
            poz(Poz.ALAP, 0);
        } else if (allapot == Allapot.TANCOL && tancVege == 0) tancVege = SystemClock.uptimeMillis() + TANC_VEGE;
        valtozott.run();
    }

    /** Megeszik egy almát. */
    void egyel() {
        if (alszik()) return;
        valt(Allapot.EBREN);
        mozdulat = null;
        erintve = SystemClock.uptimeMillis();
        poz(Poz.ESZIK, ESZIK_MS);
    }

    boolean eszik() { return most == Poz.ESZIK; }

    void csinald(Mozdulat m) {
        if (alszik()) return;
        valt(Allapot.EBREN);
        mozdulat = elozoMozdulat = m;
        mozdulatOta = erintve = SystemClock.uptimeMillis();
        fx.mag = rnd.nextFloat() * 100;
        poz(m.poz, m.poz == Poz.ALAP ? 0 : m.hossz);
        if (m.szarnycsapas) szarnycsapas();
    }

    private Mozdulat veletlen() {
        Mozdulat m;
        do m = Mozdulat.values()[rnd.nextInt(Mozdulat.values().length)]; while (m == elozoMozdulat);
        return m;
    }

    private void koppint() {
        long now = SystemClock.uptimeMillis();
        erintve = now;
        if (alszik() || allapot == Allapot.TANCOL) return; // ezeket a gombjuk állítja meg
        if (allapot == Allapot.SZUNDI) { felebred(); return; }
        if (now - utolsoKoppintas < 350) { utolsoKoppintas = 0; egyel(); return; }
        utolsoKoppintas = now;
        if (!eszik()) csinald(veletlen());
    }

    private void felebred() { valt(Allapot.EBREN); poz(Poz.INTEGET, 1600); szarnycsapas(); }

    private void poz(Poz p, long meddig) {
        long now = SystemClock.uptimeMillis();
        if (p != most) { elobb = most; most = p; pozOta = now; }
        pozVege = meddig > 0 ? now + meddig : 0;
    }

    private void szarnycsapas() { szarnyOta = SystemClock.uptimeMillis(); }

    /** Kezébe veszi az ajándékot, ami vele együtt mozog. A teljes képek fehér keretet kapnak. */
    void kezbe(Bitmap b, boolean keret) {
        if (alszik()) return;
        kezben = b;
        kezbenKeret = keret;
        kezbenVege = SystemClock.uptimeMillis() + TART_MS;
        float k = (keret ? 350f : 390f) / Math.max(b.getWidth(), b.getHeight()), w = b.getWidth() * k / 2, h = b.getHeight() * k / 2;
        kezbenHely.set(750 - w, 760 - h, 750 + w, 760 + h);
        csinald(Mozdulat.SZIVEK);
    }

    void letesz() { kezben = null; }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        float s = meret(), x = (e.getX() - getWidth() / 2f) / s + (BAL + JOBB) / 2, y = (e.getY() - talaj()) / s + LENT;
        if (kezben != null && kezbenHely.contains(x, y)) letesz();
        else if (x > BAL && x < JOBB && y > FENT && y < LENT) koppint();
        return true;
    }

    // ------------------------------------------------------------ elhelyezés

    /** Ennyi hely maradjon szabadon fent és lent a gomboknak. */
    void hely(int fent, int lent) { felso = fent; also = lent; invalidate(); }

    private float meret() { return Math.min(getWidth() / SZEL, (getHeight() - felso - also) / MAG) * 0.98f; }

    private float talaj() { return felso + (getHeight() - felso - also + MAG * meret()) / 2f; }

    /** A sárkánykép egy pontja a nézeten belül. */
    float[] pont(float x, float y) { return new float[]{getWidth() / 2f + (x - (BAL + JOBB) / 2) * meret(), talaj() + (y - LENT) * meret()}; }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        eg.setShader(new LinearGradient(0, 0, 0, h, 0xFF1D1640, 0xFF3D2A6B, Shader.TileMode.CLAMP));
    }

    // ------------------------------------------------------------ rajzolás

    // a mozdulat hatása egy képkockára
    private float eX, eY, fok, nyX, nyY, szarny;
    private int szajKep;
    private boolean csukva;

    private void idozites(long now) {
        if (allapot == Allapot.TANCOL && tancVege > 0 && now >= tancVege) valt(Allapot.EBREN);
        if (allapot == Allapot.SZUNDI && now >= szundiVege) felebred();
        if (mozdulat != null && now - mozdulatOta >= mozdulat.hossz) mozdulat = null;
        if (pozVege > 0 && now >= pozVege) poz(Poz.ALAP, 0);
        if (kezben != null && now >= kezbenVege) letesz();
        if (now >= kovPislogas) { pislogVege = now + 140; kovPislogas = now + (rnd.nextInt(5) == 0 ? 320 : 2500 + rnd.nextInt(3500)); }
        if (allapot != Allapot.EBREN || mozdulat != null || most != Poz.ALAP) return;
        if (zeneSzol) { valt(Allapot.TANCOL); return; }
        if (now - erintve > SZUNDI_UTAN) { // hosszú csend után rövid szundi
            valt(Allapot.SZUNDI);
            poz(Poz.ALVO, 0);
            szundiVege = now + 25_000 + rnd.nextInt(20_000);
        } else if (now >= kovMagatol) { // néha magától is csinál valamit
            long e = erintve;
            if (rnd.nextInt(3) == 0) poz(Poz.INTEGET, 1500); else csinald(veletlen());
            erintve = e; // ez nem számít simogatásnak
            kovMagatol = now + 25_000 + rnd.nextInt(25_000);
        } else if (now >= kovSzarny) { szarnycsapas(); kovSzarny = now + 7000 + rnd.nextInt(9000); }
    }

    private static float magasan(float p) { return p < 0.25f ? lagy(p / 0.25f) : p > 0.8f ? 1 - lagy((p - 0.8f) / 0.17f) : 1; }

    private static float porgo(float p) { float v = cos(2 * Math.PI * lagy(p)); return Math.abs(v) < 0.05f ? (v < 0 ? -0.05f : 0.05f) : v; }

    private void mozog(float p, float t) {
        float e, q;
        switch (mozdulat) {
            case UGRAS:
                q = p * 2;
                if (q < 1) { eY = -sin(q * Math.PI) * 0.16f; float ny = Math.max(0, Math.max(0.12f - q, q - 0.88f)) * 0.6f; nyX = 1 + ny; nyY = 1 - ny; }
                break;
            case SZIVEK: eY = -Math.abs(sin(p * Math.PI * 4)) * 0.02f * ivel(p, 0.05f, 0.3f); break;
            case TANCLEPES: tancol(p * 8, ivel(p, 0.08f, 0.1f)); break;
            case PORGES:
                eY = -sin(p * Math.PI) * 0.22f; nyX = porgo(p); szajKep = 3;
                if (p > 0.9f) nyY = 1 - (p - 0.9f) * 0.8f;
                break;
            case REPULES:
                e = magasan(p);
                eY = -e * 0.28f - sin(t * 4) * 0.02f * e; eX = sin(t * 1.6) * 0.04f * e; fok = sin(t * 1.6 + 1) * 4 * e; szajKep = 3;
                if (p < 0.97f) szarny = sin(t * 22) * 22 + 6;
                if (p > 0.95f) nyY = 1 - sin((p - 0.95f) * 20 * Math.PI) * 0.08f;
                break;
            case BUBOREK: szajKep = p < 0.85f ? 1 : 2; fok = sin(p * Math.PI * 6) * 1.5f; break;
            case CSILLAGOK: e = sin(hatar(p / 0.35f) * Math.PI); nyX = nyY = 1 + 0.07f * e; eY = -0.04f * e; break;
            case TUSSZENTES:
                if (p < 0.45f) { e = lagy(p / 0.45f); fok = -6 * e; nyY = 1 + 0.03f * e; eY = -0.01f * e; szajKep = 3; csukva = p > 0.25f; }
                else { q = (p - 0.45f) / 0.55f; fok = 9 * (float) Math.exp(-q * 6) * cos(q * 18); nyY = 1 - 0.05f * (float) Math.exp(-q * 8); szajKep = q < 0.25f ? 0 : 2; csukva = q < 0.2f; }
                break;
            case SZIVARVANY: eY = -0.015f * sin(p * Math.PI); break;
            case PILLANGO: if (p > 0.33f && p < 0.62f) fok = -2.5f * sin((p - 0.33f) / 0.29f * Math.PI); break;
            case GONDOLKODAS: e = ivel(p, 0.15f, 0.2f); fok = (-6 + sin(p * Math.PI * 4) * 2.5f) * e; eX = -0.01f * e; szajKep = 0; break;
            case DOBAS:
                if (p < 0.45f) { e = lagy(p / 0.45f); fok = -9 * e; eY = -0.02f * e; nyY = 1 + 0.03f * e; }
                else { q = (p - 0.45f) / 0.55f; fok = -9 + 21 * lagy(q * 2.2f) - 12 * lagy(q * 2.2f - 1.2f); eX = 0.03f * sin(q * Math.PI); szarny = 16 * sin(q * Math.PI); szajKep = 3; }
                break;
            case KONFETTI:
                e = ivel(p, 0.05f, 0.1f);
                eY = -Math.abs(sin(p * Math.PI * 3)) * 0.13f * e; fok = sin(p * Math.PI * 3) * 4 * e;
                break;
            case FEJRAZAS: fok = sin(p * Math.PI * 7) * 7 * ivel(p, 0.1f, 0.25f); szajKep = 1; csukva = p > 0.15f && p < 0.3f; break;
            case BOLINTAS: e = Math.abs(sin(p * Math.PI * 2)); eY = 0.012f * e; nyY = 1 - 0.03f * e; fok = 3 * e; break;
            default:
        }
    }

    private void tancol(float utem, float ero) {
        float s = sin(Math.PI * utem);
        eY = -Math.abs(s) * 0.05f * ero;
        fok = 7 * s * ero;
        eX = 0.03f * s * ero;
        szarny = 12 * Math.abs(s) * ero;
        if (ero > 0.5f) szajKep = (int) utem % 2 == 0 ? 3 : 2;
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float t = (now - kezdet) / 1000f, tancEro = 0;
        idozites(now);
        eX = eY = fok = szarny = 0;
        nyX = nyY = 1;
        szajKep = 2;
        csukva = false;
        float p = mozdulat == null ? 0 : (now - mozdulatOta) / (float) mozdulat.hossz;
        if (mozdulat != null) mozog(p, t);
        if (allapot == Allapot.TANCOL) {
            tancEro = Math.min(1, (now - allapotOta) / 350f) * (tancVege > 0 ? hatar((tancVege - now) / (float) TANC_VEGE) : 1);
            float utem = (now - allapotOta) / 450f, benne = utem % 16;
            tancol(utem, tancEro);
            if (benne >= 14 && tancVege == 0) { nyX = porgo((benne - 14) / 2); eY -= sin((benne - 14) / 2 * Math.PI) * 0.12f; } // időnként pördül egyet
        }
        szarny += sin(t * 1.4) * 2.5f;
        if (szarnyOta > 0) {
            float q = (now - szarnyOta) / 900f;
            if (q >= 1) szarnyOta = -1; else szarny += sin(q * Math.PI * 6) * 14 * (1 - q);
        }

        int w = getWidth(), h = getHeight();
        egbolt(c, t, w, h);
        boolean alvo = most == Poz.ALVO;
        float s = meret(), m = MAG * s, talaj = talaj(), leveg = sin(t * (alvo ? 1.1 : 2)), mely = alvo ? 0.014f : 0.008f;
        if (mozdulat == Mozdulat.REPULES) fx.repulesArnyek(c, p, magasan(p), w / 2f, talaj, s);

        c.save();
        c.translate(w / 2f + eX * m, talaj + leveg * (alvo ? 0.004f : 0.008f) * m + eY * m);
        c.rotate(fok + (alvo ? 0 : sin(t * 0.9) * 1.6f));
        c.scale(s * (1 - leveg * mely / 2) * nyX, s * (1 + leveg * mely) * nyY);
        c.translate(-(BAL + JOBB) / 2, -LENT);
        if (mozdulat == Mozdulat.SZIVARVANY) fx.szivarvany(c, p);
        float k = Math.min(1, (now - pozOta) / (float) ATTUNES);
        if (k < 1) {
            rajzol(c, elobb, false);
            c.saveLayerAlpha(0, 0, 1024, 1024, (int) (k * 255));
            rajzol(c, most, csukva || now < pislogVege);
            c.restore();
        } else rajzol(c, most, csukva || now < pislogVege);
        if (alvo) fx.alvas(c, t);
        if (kezben != null) kezben(c, t);
        if (mozdulat != null) fx.elotte(c, mozdulat, p, t);
        if (tancEro > 0) fx.tanc(c, (now - allapotOta) / 1000f, tancEro);
        c.restore();
        if (mozdulat == Mozdulat.HOESES) fx.ho(c, p, t, w, h, dp);
        postInvalidateOnAnimation();
    }

    private void rajzol(Canvas c, Poz p, boolean becsukva) {
        if (p == Poz.ALAP) { // a szárnyak a test mögött, a vállnál forognak
            c.save(); c.rotate(szarny, 462, 555); c.drawBitmap(szarnyB, 67, 497, kep); c.restore();
            c.save(); c.rotate(-szarny, 561, 551); c.drawBitmap(szarnyJ, 560, 493, kep); c.restore();
        }
        c.drawBitmap(poz[p.ordinal()], 0, 0, kep);
        if (p != Poz.ALAP) return;
        c.drawBitmap(szaj[szajKep], 429, 408, kep);
        if (becsukva) c.drawBitmap(pislogas, 289, 202, kep);
    }

    private void kezben(Canvas c, float t) {
        c.save();
        c.rotate(sin(t * 1.7) * 4 + (kezbenKeret ? 5 : 0), kezbenHely.centerX(), kezbenHely.centerY());
        if (kezbenKeret) {
            kep.setColor(0xFFFFFFFF);
            c.drawRoundRect(kezbenHely.left - 14, kezbenHely.top - 14, kezbenHely.right + 14, kezbenHely.bottom + 14, 22, 22, kep);
        }
        c.drawBitmap(kezben, null, kezbenHely, kep);
        c.restore();
    }

    private void egbolt(Canvas c, float t, int w, int h) {
        c.drawRect(0, 0, w, h, eg);
        for (float[] e : egbolt) {
            csillag.setAlpha((int) (255 * (0.25f + 0.75f * Math.abs(sin(t * e[4] + e[3])))));
            float x = e[0] * w, y = e[1] * h, r = e[2] * dp * 0.7f;
            c.drawCircle(x, y, r, csillag);
            if (e[2] < 2.3f) continue;
            c.drawRect(x - r * 3, y - r * 0.25f, x + r * 3, y + r * 0.25f, csillag);
            c.drawRect(x - r * 0.25f, y - r * 3, x + r * 0.25f, y + r * 3, csillag);
        }
    }
}
