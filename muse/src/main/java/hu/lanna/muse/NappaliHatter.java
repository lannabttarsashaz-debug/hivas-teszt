package hu.lanna.muse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/** Puha, mesebeli nappali háttér: türkiz ég, felhők, napfény, zöld dombok, virágok, csillámok. */
public class NappaliHatter extends View {

    private final Paint sky = new Paint(), sun = new Paint(Paint.ANTI_ALIAS_FLAG), p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hill = new Path();
    private final long start = SystemClock.uptimeMillis();
    private final float[] fx = new float[26], fy = new float[26], fr = new float[26];
    private final int[] fc = new int[26];
    private final float[] spx = new float[18], spy = new float[18], spp = new float[18];

    public NappaliHatter(Context c) {
        super(c);
        Random r = new Random(11);
        int[] cols = {0xFFFFFFFF, 0xFFFFE27A, 0xFFFFB7CF, 0xFFFFFFFF, 0xFFC9B8FF};
        for (int i = 0; i < fx.length; i++) {
            fx[i] = r.nextFloat(); fy[i] = 0.62f + r.nextFloat() * 0.36f;
            fr[i] = 0.6f + r.nextFloat() * 0.6f; fc[i] = cols[i % cols.length];
        }
        for (int i = 0; i < spx.length; i++) { spx[i] = r.nextFloat(); spy[i] = r.nextFloat() * 0.7f; spp[i] = r.nextFloat() * 6.28f; }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        sky.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF9EDFE0, 0xFFD6F1E4, 0xFFF6F0D8}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
        sun.setShader(new RadialGradient(w * 0.82f, h * 0.12f, Math.max(w, h) * 0.45f, 0x88FFF3C4, 0x00FFF3C4, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        c.drawRect(0, 0, w, h, sky);
        c.drawRect(0, 0, w, h, sun);

        // felhők lassan úsznak
        p.setColor(0xCCFFFFFF);
        for (int i = 0; i < 3; i++) {
            float cw = w * (0.34f + i * 0.06f);
            float x = ((t * (6 + i * 3) + i * w * 0.45f) % (w + cw * 1.6f)) - cw * 0.8f;
            float y = h * (0.06f + i * 0.09f);
            cloud(c, x, y, cw);
        }

        // dombok
        p.setColor(0xFFB6E3B0);
        hill.reset();
        hill.moveTo(0, h * 0.58f);
        hill.cubicTo(w * 0.3f, h * 0.50f, w * 0.55f, h * 0.62f, w, h * 0.53f);
        hill.lineTo(w, h); hill.lineTo(0, h); hill.close();
        c.drawPath(hill, p);
        p.setColor(0xFF9AD6A0);
        hill.reset();
        hill.moveTo(0, h * 0.70f);
        hill.cubicTo(w * 0.35f, h * 0.63f, w * 0.7f, h * 0.74f, w, h * 0.66f);
        hill.lineTo(w, h); hill.lineTo(0, h); hill.close();
        c.drawPath(hill, p);

        // virágok
        for (int i = 0; i < fx.length; i++) {
            float x = fx[i] * w, y = fy[i] * h;
            if (y < h * 0.66f + (fx[i] - 0.5f) * h * 0.05f) continue;
            float r = fr[i] * 7 * getResources().getDisplayMetrics().density;
            p.setColor(fc[i]);
            for (int k = 0; k < 5; k++) {
                double a = k * Math.PI * 2 / 5 + t * 0.2 * (i % 2 == 0 ? 1 : -1) * 0.1;
                c.drawCircle(x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, r * 0.7f, p);
            }
            p.setColor(0xFFF6C342);
            c.drawCircle(x, y, r * 0.55f, p);
        }

        // csillámok
        for (int i = 0; i < spx.length; i++) {
            float a = (float) (0.5 + 0.5 * Math.sin(t * 1.7 + spp[i]));
            p.setColor(0xFFFFF6C8);
            p.setAlpha((int) (200 * a * a));
            float x = spx[i] * w, y = spy[i] * h, s = 3 + 4 * a;
            c.drawCircle(x, y, s * 0.5f, p);
            c.drawRect(x - s * 1.6f, y - 0.8f, x + s * 1.6f, y + 0.8f, p);
            c.drawRect(x - 0.8f, y - s * 1.6f, x + 0.8f, y + s * 1.6f, p);
        }
        p.setAlpha(255);
        postInvalidateDelayed(50);
    }

    private void cloud(Canvas c, float x, float y, float cw) {
        float r = cw * 0.18f;
        c.drawCircle(x + cw * 0.25f, y + r * 0.4f, r, p);
        c.drawCircle(x + cw * 0.45f, y, r * 1.35f, p);
        c.drawCircle(x + cw * 0.68f, y + r * 0.3f, r * 1.1f, p);
        c.drawRect(x + cw * 0.22f, y + r * 0.4f, x + cw * 0.75f, y + r * 1.4f, p);
    }
}
