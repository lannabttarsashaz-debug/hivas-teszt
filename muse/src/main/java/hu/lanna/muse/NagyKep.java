package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import static hu.lanna.muse.Mat.*;

/** Egy ajándék az egész képernyőn: becsomagolt dobozként (dal esetén zenedobozként) jön (vagy rögtön kibontva), bökésre kinyílik, a végén a ládájába repül. */
public class NagyKep extends View {

    static final long REPUL_MS = 480; // ennyi idő alatt repül a ládába
    private static final long CSODAL_MS = 1200; // kibontás után ennyi ideig nem csukható be véletlenül

    private final Bitmap kep, doboz, fedel;
    private final boolean atlatszo;
    private final Runnable kinyilt, becsuk;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), kp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final BitmapShader arnyalo;
    private final Matrix m = new Matrix();
    private final RectF r = new RectF();
    private final float dp;
    private final long kezdet = SystemClock.uptimeMillis();
    private long nyitva, repul;
    private float celX, celY;

    /** kinyilt == null: nincs doboz, rögtön a kép látszik. becsuk: a felhasználó be akarja csukni. */
    NagyKep(Context c, Bitmap kep, boolean atlatszo, boolean zene, Runnable kinyilt, Runnable becsuk) {
        super(c);
        this.kep = kep;
        this.atlatszo = atlatszo;
        this.kinyilt = kinyilt;
        this.becsuk = becsuk;
        dp = c.getResources().getDisplayMetrics().density;
        arnyalo = new BitmapShader(kep, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        kp.setShader(arnyalo);
        doboz = kinyilt == null ? null : BitmapFactory.decodeResource(getResources(), zene ? R.drawable.zenedoboz : R.drawable.aj_doboz);
        fedel = kinyilt == null || zene ? null : BitmapFactory.decodeResource(getResources(), R.drawable.aj_fedel);
        if (kinyilt == null) nyitva = kezdet - CSODAL_MS / 2;
    }

    /** Elindul a ládája felé; a levételéről az gondoskodik, aki kitette. */
    void repul(float x, float y) {
        if (repul > 0) return;
        celX = x;
        celY = y;
        repul = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        long now = SystemClock.uptimeMillis();
        if (e.getActionMasked() != MotionEvent.ACTION_UP || repul > 0) return true;
        if (nyitva == 0) {
            if (now - kezdet < 400) return true;
            nyitva = now;
            kinyilt.run();
        } else if (now - nyitva > CSODAL_MS) becsuk.run();
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float w = getWidth(), h = getHeight(), t = (now - kezdet) / 1000f, o = nyitva == 0 ? 0 : (now - nyitva) / 1000f;
        float el = repul == 0 ? 0 : lagy((now - repul) / (float) REPUL_MS), latszik = 1 - el;
        float cx = w / 2, cy = h * 0.47f, old = Math.min(w * 0.92f, h * 0.74f);
        c.drawColor((int) (0xE6 * hatar(t * 3) * latszik) << 24 | 0x1B1038);

        if (nyitva > 0) { // fénysugarak
            c.save();
            c.rotate(t * 9, cx, cy);
            p.setColor((int) (34 * hatar(o * 2) * latszik) << 24 | 0xFFE48A);
            float R = Math.max(w, h);
            for (int i = 0; i < 12; i++) c.drawArc(cx - R, cy - R, cx + R, cy + R, i * 30, 13, true, p);
            c.restore();
            p.setAlpha(255);
        }

        c.save();
        if (el > 0) {
            c.translate((celX - cx) * el, (celY - cy) * el);
            c.scale(1 - 0.9f * el, 1 - 0.9f * el, cx, cy);
        }
        if (doboz != null && o < 0.7f) doboz(c, cx, cy, Math.min(w, h) * (fedel == null ? 0.8f : 0.62f) * (0.6f + 0.4f * hatar(t * 3)), t, o);
        if (nyitva > 0) kep(c, cx, cy, old, t, o);
        c.restore();

        if (nyitva > 0) for (int i = 0; i < 26; i++) { // csillámok
            float u = zaj(i, 0, 0), v = zaj(i, 6, 0), q = (t * (0.18f + 0.2f * v) + u) % 1f, s = (3 + 6 * v) * dp * sin(q * Math.PI) * hatar(o * 2) * latszik;
            float x = cx + (u - 0.5f) * w * 1.05f + sin(t + i) * 8 * dp, y = cy + old * 0.62f - q * old * 1.3f;
            p.setColor(i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFFFE27A : 0xFF9DEFE4);
            c.drawRect(x - s, y - s * 0.14f, x + s, y + s * 0.14f, p);
            c.drawRect(x - s * 0.14f, y - s, x + s * 0.14f, y + s, p);
        }
        postInvalidateOnAnimation();
    }

    private void doboz(Canvas c, float cx, float cy, float s, float t, float o) {
        float ugr = nyitva == 0 ? Math.abs(sin(t * 5)) * s * 0.06f : 0;
        p.setAlpha((int) (255 * (1 - hatar((o - 0.35f) * 4))));
        c.save();
        if (nyitva == 0) c.rotate(sin(t * 11) * 4, cx, cy + s / 2);
        r.set(cx - s / 2, cy - s / 2 - ugr, cx + s / 2, cy + s / 2 - ugr);
        c.drawBitmap(doboz, null, r, p);
        if (fedel != null) {
            r.offset(0, -s * 1.3f * o);
            c.rotate(-70 * o, cx, cy);
            c.drawBitmap(fedel, null, r, p);
        }
        c.restore();
        p.setAlpha(255);
    }

    private void kep(Canvas c, float cx, float cy, float old, float t, float o) {
        float q = doboz == null ? hatar(o / 0.6f) : hatar((o - 0.15f) / 0.7f), n = q - 1, pukk = q <= 0 ? 0 : 1 + 2.7f * n * n * n + 1.7f * n * n;
        float k = old / Math.max(kep.getWidth(), kep.getHeight()), w = kep.getWidth() * k / 2, h = kep.getHeight() * k / 2;
        c.scale(pukk, pukk, cx, cy);
        c.rotate(sin(t * 1.3) * (atlatszo ? 4 : 1.2f), cx, cy);
        if (atlatszo) { // tárgy: lebeg
            float y = cy + sin(t * 2) * old * 0.025f;
            r.set(cx - w, y - h, cx + w, y + h);
            p.setColor(0xFFFFFFFF);
            c.drawBitmap(kep, null, r, p);
            return;
        }
        float sar = 26 * dp, z = 1.04f + 0.04f * sin(t * 0.5); // teljes kép: arany keretben, lassan közelít
        p.setColor(0xFFFFD45A);
        c.drawRoundRect(cx - w - 5 * dp, cy - h - 5 * dp, cx + w + 5 * dp, cy + h + 5 * dp, sar + 5 * dp, sar + 5 * dp, p);
        m.setScale(k * z, k * z);
        m.postTranslate(cx - w * z, cy - h * z);
        arnyalo.setLocalMatrix(m);
        c.drawRoundRect(cx - w, cy - h, cx + w, cy + h, sar, sar, kp);
    }
}
