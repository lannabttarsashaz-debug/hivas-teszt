package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * Egy ajándék nagyban: a kép lassan él (közelít, billeg), körülötte csillámok szállnak.
 * Dobozzal indul, ha még nincs kibontva: bökésre kinyílik, és kiugrik belőle a kép.
 */
public class KepNezo extends View {

    private final Bitmap img, box, lid;
    private final boolean clear;
    private final Runnable onOpen, onClose;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final BitmapShader shader;
    private final Matrix m = new Matrix();
    private final RectF r = new RectF();
    private final float dp;
    private final long born = SystemClock.uptimeMillis();
    private long openAt = -1;

    /** onOpen == null: rögtön a kép látszik (a kincsesládából nézik). */
    public KepNezo(Context c, Bitmap b, boolean transparent, Runnable onOpen, Runnable onClose) {
        super(c);
        img = b;
        clear = transparent;
        this.onOpen = onOpen;
        this.onClose = onClose;
        dp = c.getResources().getDisplayMetrics().density;
        shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        ip.setShader(shader);
        boolean zart = onOpen != null;
        box = zart ? android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.aj_doboz) : null;
        lid = zart ? android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.aj_fedel) : null;
        if (!zart) openAt = born - 500;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        long now = SystemClock.uptimeMillis();
        if (openAt < 0) {
            if (now - born < 500) return true;
            openAt = now;
            onOpen.run();
        } else if (now - openAt > (onOpen != null ? 2500 : 700)) onClose.run(); // előbb lehessen megcsodálni
        return true;
    }

    private static float c01(float v) { return Math.max(0, Math.min(1, v)); }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float w = getWidth(), h = getHeight(), t = (now - born) / 1000f, o = openAt < 0 ? 0 : (now - openAt) / 1000f;
        c.drawColor(((int) (0xE6 * c01(t * 3)) << 24) | 0x1B1038);
        float cx = w / 2, cy = h * 0.47f, side = Math.min(w * 0.92f, h * 0.74f);

        // fénysugarak a kép mögött
        if (openAt >= 0) {
            c.save();
            c.rotate(t * 9, cx, cy);
            p.setStyle(Paint.Style.FILL);
            p.setColor(((int) (34 * c01(o * 2)) << 24) | 0xFFE48A);
            float R = Math.max(w, h);
            for (int i = 0; i < 12; i++) c.drawArc(cx - R, cy - R, cx + R, cy + R, i * 30, 13, true, p);
            c.restore();
        }

        if (box != null && o < 0.7f) { // a doboz: ugrál, majd felpattan a fedele
            float s = Math.min(w, h) * 0.62f * (0.6f + 0.4f * c01(t * 3)), a = 1 - c01((o - 0.35f) * 4);
            float hop = openAt < 0 ? Math.abs((float) Math.sin(t * 5)) * s * 0.06f : 0;
            p.setAlpha((int) (255 * a));
            c.save();
            c.rotate(openAt < 0 ? (float) Math.sin(t * 11) * 4 : 0, cx, cy + s / 2);
            r.set(cx - s / 2, cy - s / 2 - hop, cx + s / 2, cy + s / 2 - hop);
            c.drawBitmap(box, null, r, p);
            r.offset(0, -s * 1.3f * o);
            c.rotate(-70 * o, cx, cy);
            c.drawBitmap(lid, null, r, p);
            c.restore();
            p.setAlpha(255);
        }

        if (openAt >= 0) {
            float q = c01((o - 0.15f) / 0.7f), pop = q <= 0 ? 0 : 1 + 2.7f * (float) Math.pow(q - 1, 3) + 1.7f * (float) Math.pow(q - 1, 2);
            float k = side / Math.max(img.getWidth(), img.getHeight()), iw = img.getWidth() * k, ih = img.getHeight() * k;
            c.save();
            c.scale(pop, pop, cx, cy);
            c.rotate((float) Math.sin(t * 1.3) * (clear ? 4 : 1.2f), cx, cy);
            if (clear) { // tárgy: lebeg
                float dy = (float) Math.sin(t * 2) * side * 0.025f;
                r.set(cx - iw / 2, cy - ih / 2 + dy, cx + iw / 2, cy + ih / 2 + dy);
                p.setColor(0xFFFFFFFF);
                c.drawBitmap(img, null, r, p);
            } else { // jelenet: arany keretben, lassan közelít
                r.set(cx - iw / 2, cy - ih / 2, cx + iw / 2, cy + ih / 2);
                float rad = 26 * dp, z = 1.04f + 0.04f * (float) Math.sin(t * 0.5);
                p.setColor(0xFFFFD45A);
                r.inset(-5 * dp, -5 * dp);
                c.drawRoundRect(r, rad + 5 * dp, rad + 5 * dp, p);
                r.inset(5 * dp, 5 * dp);
                m.setScale(k * z, k * z);
                m.postTranslate(cx - iw * z / 2, cy - ih * z / 2);
                shader.setLocalMatrix(m);
                c.drawRoundRect(r, rad, rad, ip);
            }
            c.restore();
            for (int i = 0; i < 26; i++) { // csillámok
                double s1 = Math.sin(i * 12.9898) * 43758.5453, s2 = Math.sin(i * 78.233) * 24634.6345;
                float u = (float) (s1 - Math.floor(s1)), v = (float) (s2 - Math.floor(s2)), life = (t * (0.18f + 0.2f * v) + u) % 1f;
                float x = cx + (u - 0.5f) * w * 1.05f + (float) Math.sin(t + i) * 8 * dp, y = cy + side * 0.62f - life * side * 1.3f;
                float sz = (3 + 6 * v) * dp * (float) Math.sin(life * Math.PI) * c01(o * 2);
                p.setColor(i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFFFE27A : 0xFF9DEFE4);
                c.drawRect(x - sz, y - sz * 0.14f, x + sz, y + sz * 0.14f, p);
                c.drawRect(x - sz * 0.14f, y - sz, x + sz * 0.14f, y + sz, p);
            }
        }
        postInvalidateOnAnimation();
    }
}
