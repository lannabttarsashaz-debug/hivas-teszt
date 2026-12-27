package hu.lanna.muse;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import static hu.lanna.muse.Mat.*;

/** Ami a sárkány körül megjelenik: szívek, buborékok, csillagok, hó, pillangó… A képpontok az 1024×1024-es sárkányképen értendők. */
final class Effektek {

    private static final int ARANY = 0xFFFFD45A, TURKIZ = 0xFF7FE3D6, ROZSA = 0xFFFF8FB8, LILA = 0xFFE9DDFF, FEHER = 0xFFFFFFFF;
    private static final String[] HANGJEGY = {"♪", "♫", "♪", "♬"};
    private static final int[] HANGJEGY_SZIN = {ARANY, TURKIZ, ROZSA, LILA};

    private final Paint tolt = new Paint(Paint.ANTI_ALIAS_FLAG), vonal = new Paint(Paint.ANTI_ALIAS_FLAG),
            betu = new Paint(Paint.ANTI_ALIAS_FLAG), zzz = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path sziv = new Path(), csillag = new Path(), csepp = new Path();
    private final RectF r = new RectF();
    /** Mozdulatonként új szám, hogy ne legyen kétszer ugyanolyan. */
    float mag;

    Effektek() {
        vonal.setStyle(Paint.Style.STROKE);
        vonal.setStrokeCap(Paint.Cap.ROUND);
        betu.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        betu.setTextAlign(Paint.Align.CENTER);
        zzz.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        zzz.setColor(LILA);
        sziv.moveTo(0, 0.38f);
        sziv.cubicTo(-0.62f, -0.02f, -0.5f, -0.6f, 0, -0.25f);
        sziv.cubicTo(0.5f, -0.6f, 0.62f, -0.02f, 0, 0.38f);
        sziv.close();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            float s = i % 2 == 0 ? 1 : 0.45f;
            if (i == 0) csillag.moveTo(cos(a) * s, sin(a) * s); else csillag.lineTo(cos(a) * s, sin(a) * s);
        }
        csillag.close();
        csepp.moveTo(0, -62);
        csepp.lineTo(-23, -10);
        csepp.lineTo(23, -10);
        csepp.close();
    }

    private float z(int i, int k) { return zaj(i, k, mag); }

    private void szin(int szin, float a) { tolt.setColor(szin); tolt.setAlpha((int) (255 * hatar(a))); }

    private void alak(Canvas c, Path mit, float x, float y, float meret, float fok, int szin, float a) {
        c.save();
        c.translate(x, y);
        c.rotate(fok);
        c.scale(meret, meret);
        szin(szin, a);
        c.drawPath(mit, tolt);
        c.restore();
    }

    private void felirat(Canvas c, String s, float x, float y, float meret, float fok, int szin, float a) {
        betu.setTextSize(meret);
        betu.setColor(szin);
        betu.setAlpha((int) (255 * hatar(a)));
        c.save();
        c.rotate(fok, x, y);
        c.drawText(s, x, y, betu);
        c.restore();
    }

    /** A sárkány előtt, vele együtt mozogva. */
    void elotte(Canvas c, Mozdulat m, float p, float t) {
        switch (m) {
            case SZIVEK: szivek(c, p); break;
            case TANCLEPES: for (int i = 0; i < 8; i++) hangjegy(c, i, (p - i * 0.1f) / 0.42f, 1); break;
            case PORGES: porges(c, p); break;
            case BUBOREK: buborekok(c, p); break;
            case CSILLAGOK: csillagok(c, p); break;
            case TUSSZENTES: tusszentes(c, p); break;
            case PILLANGO: pillango(c, p, t); break;
            case GONDOLKODAS: kerdojelek(c, p); break;
            case DOBAS: dobottCsillag(c, p); break;
            case KONFETTI: konfetti(c, p); break;
            case FEJRAZAS: izzadsag(c, p); break;
            default:
        }
    }

    private void szivek(Canvas c, float p) {
        int[] sz = {0xFFFF6FA5, ROZSA, 0xFFFF4F8B, 0xFFFFB3CE};
        for (int i = 0; i < 9; i++) {
            float q = (p - i * 0.075f) / 0.5f;
            if (q <= 0 || q >= 1) continue;
            alak(c, sziv, 330 + z(i, 1) * 480 + sin(q * 6 + i) * 30, 330 - q * 360, 34 + 30 * lagy(q * 2) + z(i, 2) * 14,
                    sin(q * 5 + i) * 15, sz[i % 4], Math.min(q * 5, (1 - q) * 3));
        }
    }

    private void hangjegy(Canvas c, int i, float q, float a) {
        if (q <= 0 || q >= 1) return;
        int old = i % 2 == 0 ? -1 : 1;
        felirat(c, HANGJEGY[i % 4], (old < 0 ? 240 : 800) + old * q * 90 + sin(q * 8 + i) * 25, 360 - q * 320, 70 + (i % 3) * 14,
                sin(q * 6 + i) * 15, HANGJEGY_SZIN[i % 4], a * Math.min(1, Math.min(q * 5, (1 - q) * 3)));
    }

    /** Folyamatos tánc közben körbe-körbe szálló hangjegyek. */
    void tanc(Canvas c, float mp, float ero) {
        for (int i = 0; i < 8; i++) hangjegy(c, i, (mp / 1.6f + i / 8f) % 1f, ero);
    }

    private void porges(Canvas c, float p) {
        for (int i = 0; i < 10; i++) {
            double a = p * Math.PI * 3 + i * Math.PI / 5;
            alak(c, csillag, 510 + cos(a) * 470, 560 + sin(a) * 300, 18 + (i % 3) * 8, (float) (a * 57), i % 2 == 0 ? ARANY : FEHER, sin(p * Math.PI));
        }
    }

    private void buborekok(Canvas c, float p) {
        for (int i = 0; i < 10; i++) {
            float q = (p - i * 0.075f) / 0.5f;
            if (q <= 0 || q >= 1) continue;
            float x = 583 + (z(i, 4) - 0.5f) * 500 * lagy(q) + sin(q * 7 + i) * 25, y = 485 - q * 470;
            float s = (14 + 34 * lagy(q * 1.5f) + z(i, 5) * 10) * (q > 0.9f ? 1 + (q - 0.9f) * 4 : 1), a = Math.min(1, Math.min(q * 6, (1 - q) * 4));
            szin(0xFFBDF4FF, 0.16f * a);
            c.drawCircle(x, y, s, tolt);
            vonal.setStrokeWidth(4);
            vonal.setColor(0xFFD9FBFF);
            vonal.setAlpha((int) (210 * a));
            c.drawCircle(x, y, s, vonal);
            szin(FEHER, 0.9f * a);
            c.drawCircle(x - s * 0.38f, y - s * 0.38f, s * 0.18f, tolt);
        }
    }

    private void csillagok(Canvas c, float p) {
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI / 7 + z(i, 6) * 0.3;
            float d = 120 + 560 * lagy(p / 0.7f) * (0.75f + z(i, 7) * 0.35f);
            alak(c, csillag, 515 + cos(a) * d, 540 + sin(a) * d * 0.85f, 24 + z(i, 8) * 22, p * 360 + i * 30, i % 3 == 0 ? FEHER : ARANY, Math.min(p * 8, (1 - p) * 2.5f));
        }
    }

    private void tusszentes(Canvas c, float p) {
        if (p < 0.45f) return;
        float q = (p - 0.45f) / 0.55f, a = hatar((1 - q) * 1.6f);
        for (int i = 0; i < 8; i++) {
            double f = -Math.PI / 2 + (i - 3.5) * 0.35;
            float d = 40 + 230 * lagy(q * 1.3f) * (0.6f + z(i, 9) * 0.5f);
            szin(0xFFFFF3FA, a * 0.8f);
            c.drawCircle(578 + cos(f) * d, 442 + sin(f) * d * 0.7f, 26 + 30 * q + z(i, 10) * 14, tolt);
        }
        for (int i = 0; i < 7; i++) {
            double f = -Math.PI / 2 + (i - 3) * 0.45;
            float d = 60 + 380 * lagy(q);
            alak(c, csillag, 578 + cos(f) * d, 422 + sin(f) * d * 0.8f, 14 + (i % 3) * 7, q * 300, i % 2 == 0 ? ARANY : TURKIZ, a);
        }
        felirat(c, "Hapci!", 800, 210 - 40 * q, 110, 0, 0xFFFFE9A8, a * Math.min(1, q * 6));
    }

    private void kerdojelek(Canvas c, float p) {
        for (int i = 0; i < 3; i++) {
            float q = (p * 1.4f + i * 0.33f) % 1f;
            felirat(c, "?", 790 + i * 55 + sin(q * 6 + i) * 12, 260 - q * 170, 80 + i * 22, 0, i == 1 ? TURKIZ : ARANY,
                    ivel(p, 0.12f, 0.2f) * Math.min(1, Math.min(q * 4, (1 - q) * 3)));
        }
    }

    /** Egy csillagot hajít el, ami csillámot húz maga után. */
    private void dobottCsillag(Canvas c, float p) {
        for (int i = 0; i < 7; i++) {
            float q = (p - 0.42f - i * 0.025f) / 0.5f;
            if (q <= 0 || q >= 1) continue;
            alak(c, csillag, 760 + q * 420, 560 - sin(q * Math.PI * 0.8) * 460, i == 0 ? 52 : 24 - i * 3, q * 540, i % 2 == 0 ? ARANY : FEHER, Math.min(1, (1 - q) * 3) * (1 - i * 0.12f));
        }
    }

    private void konfetti(Canvas c, float p) {
        int[] sz = {0xFFFF6FA5, ARANY, 0xFF5BC8B8, 0xFF9B7BFF, 0xFFFF9F43, TURKIZ};
        for (int i = 0; i < 36; i++) {
            float q = (p - z(i, 7) * 0.25f) / 0.75f;
            if (q <= 0 || q >= 1) continue;
            double a = -Math.PI / 2 + (z(i, 1) - 0.5f) * 2.6f;
            float v = 420 + z(i, 2) * 380;
            szin(sz[i % 6], (1 - q) * 3);
            c.save();
            c.translate(511 + cos(a) * v * q, 330 + sin(a) * v * q + 620 * q * q);
            c.rotate(q * 1440 * (z(i, 3) - 0.5f));
            c.drawRect(-14, -7, 14, 7, tolt);
            c.restore();
        }
    }

    private void izzadsag(Canvas c, float p) {
        float a = ivel(p, 0.15f, 0.3f);
        c.save();
        c.translate(270, 230 + p * 70);
        szin(0xFF7FC8F0, 0.86f * a);
        c.drawCircle(0, 0, 26, tolt);
        c.drawPath(csepp, tolt);
        szin(FEHER, 0.8f * a);
        c.drawCircle(-8, -6, 7, tolt);
        c.restore();
    }

    /** A sárkány mögött. */
    void szivarvany(Canvas c, float p) {
        int[] sz = {0xFFFF6B6B, 0xFFFFA94D, 0xFFFFE066, 0xFF8CE99A, 0xFF74C0FC, 0xFF9775FA, 0xFFE599F7};
        float a = Math.min(1, (1 - p) * 4);
        vonal.setStrokeWidth(24);
        for (int i = 0; i < sz.length; i++) {
            float s = 560 - i * 24;
            r.set(511 - s, 700 - s, 511 + s, 700 + s);
            vonal.setColor(sz[i]);
            vonal.setAlpha((int) (200 * a));
            c.drawArc(r, 180, 180 * lagy(p / 0.35f), false, vonal);
        }
        szin(FEHER, 0.92f * a * hatar(p / 0.15f));
        for (int o = -1; o <= 1; o += 2) {
            float x = 511 + o * 488;
            c.drawCircle(x - 40, 712, 45, tolt);
            c.drawCircle(x + 30, 705, 55, tolt);
            c.drawCircle(x, 672, 50, tolt);
        }
    }

    /** Az egész képernyőn. */
    void ho(Canvas c, float p, float t, int w, int h, float dp) {
        float a = ivel(p, 0.08f, 0.15f);
        for (int i = 0; i < 80; i++) {
            float y = ((z(i, 12) + p * 1.6f * (0.8f + z(i, 11) * 0.9f)) % 1.15f - 0.08f) * h;
            szin(FEHER, 0.9f * a * (0.5f + 0.5f * z(i, 16)));
            c.drawCircle((z(i, 13) + sin(t * (0.8 + z(i, 14)) + i) * 0.03f) * w, y, (1.6f + z(i, 15) * 3.4f) * dp, tolt);
        }
    }

    /** Repülés közben árnyék és lehulló csillámpor. fel: 0 = földön, 1 = legmagasabban. */
    void repulesArnyek(Canvas c, float p, float fel, float cx, float talaj, float s) {
        float w = 330 * s * (1 - 0.45f * fel);
        szin(0xFF120C2A, 0.43f * (1 - 0.5f * fel));
        r.set(cx - w, talaj - 20 * s, cx + w, talaj + 20 * s);
        c.drawOval(r, tolt);
        for (int i = 0; i < 8; i++) {
            float q = (p * 3 + z(i, 17)) % 1f;
            alak(c, csillag, cx + (z(i, 18) - 0.5f) * 500 * s, talaj - fel * 236 * s * (1 - q), (6 + z(i, 19) * 6) * s * 2, q * 200, ARANY, 0.86f * fel * (1 - q));
        }
    }

    /** Berepül, leül a sárkány szarvára, aztán továbbszáll. */
    private void pillango(Canvas c, float p, float t) {
        float x = 678, y = 68, seb = 26;
        if (p < 0.33f) {
            float q = lagy(p / 0.33f);
            x = 1250 - 572 * q + sin(q * Math.PI * 2) * 200 * (1 - q);
            y = -120 + 188 * q + sin(q * Math.PI * 3) * 120 * (1 - q);
        } else if (p < 0.62f) seb = 5;
        else {
            float q = lagy((p - 0.62f) / 0.38f);
            x = 678 - 978 * q + sin(q * Math.PI * 2) * 160;
            y = 68 - 328 * q + sin(q * Math.PI * 4) * 70;
        }
        float f = 0.25f + 0.75f * Math.abs(cos(t * seb));
        c.save();
        c.translate(x, y);
        c.rotate(-15);
        for (int o = -1; o <= 1; o += 2) {
            c.save();
            c.scale(o * f, 1);
            szin(0xFFC77DFF, 0.94f);
            r.set(0, -62, 62, 4);
            c.drawOval(r, tolt);
            szin(0xFFFF8FD8, 0.94f);
            r.set(2, -2, 44, 42);
            c.drawOval(r, tolt);
            szin(0xFFFFE6FA, 0.86f);
            c.drawCircle(36, -30, 10, tolt);
            c.restore();
        }
        szin(0xFF3A2450, 1);
        r.set(-6, -40, 6, 30);
        c.drawOval(r, tolt);
        vonal.setStrokeWidth(3);
        vonal.setColor(0xFF3A2450);
        c.drawLine(0, -38, -14, -62, vonal);
        c.drawLine(0, -38, 14, -62, vonal);
        c.restore();
    }

    void alvas(Canvas c, float t) {
        for (int i = 0; i < 3; i++) {
            float q = (t * 0.35f + i / 3f) % 1f;
            zzz.setTextSize(40 + q * 50);
            zzz.setAlpha((int) (255 * sin(q * Math.PI)));
            c.drawText("z", 720 + q * 130 + sin(q * 6 + i) * 12, 220 - q * 190, zzz);
        }
    }
}
