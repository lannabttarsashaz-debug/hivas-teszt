package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/** A kis sárkány: lélegzik, pislog, és a hangra mozgatja a száját. */
public class MuseView extends View {

    private static final float IMG_W = 436f, IMG_H = 486f;
    private static final float EYE_X = 148f, EYE_Y = 112f;
    private static final int IDLE_FRAME = 2; // eredeti, mosolygós száj

    private final Bitmap[] mouth = new Bitmap[4];
    private final Bitmap eyesClosed;
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Random rnd = new Random();

    private final boolean stage; // true: teljes képernyő csillagokkal, false: lebegő
    private final long start = SystemClock.uptimeMillis();

    private volatile float level;      // 0..1, a hangmérőtől
    private float shown;               // simított hangszint
    private int frame = IDLE_FRAME;
    private long lastFrameChange;
    private long nextBlink, blinkEnd, secondBlink;
    private long jumpStart = -1;

    private float[] sx, sy, sr, sp, ss;

    public MuseView(Context c, boolean stage) {
        super(c);
        this.stage = stage;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        int[] ids = {R.drawable.muse_m0, R.drawable.muse_m1, R.drawable.muse_m2, R.drawable.muse_m3};
        for (int i = 0; i < 4; i++) mouth[i] = BitmapFactory.decodeResource(getResources(), ids[i], o);
        eyesClosed = BitmapFactory.decodeResource(getResources(), R.drawable.muse_eyes_closed, o);
        nextBlink = start + 1500;
        starPaint.setColor(0xFFFFF4D6);
        if (stage) makeStars();
    }

    private void makeStars() {
        int n = 55;
        sx = new float[n]; sy = new float[n]; sr = new float[n]; sp = new float[n]; ss = new float[n];
        Random r = new Random(7);
        for (int i = 0; i < n; i++) {
            sx[i] = r.nextFloat(); sy[i] = r.nextFloat() * 0.85f;
            sr[i] = 0.8f + r.nextFloat() * 2.2f;
            sp[i] = r.nextFloat() * 6.28f; ss[i] = 0.6f + r.nextFloat() * 1.8f;
        }
    }

    public void setLevel(float l) { level = l; }

    public void jump() { jumpStart = SystemClock.uptimeMillis(); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (stage) bgPaint.setShader(new LinearGradient(0, 0, 0, h, 0xFF1D1640, 0xFF3D2A6B, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float t = (now - start) / 1000f;
        int w = getWidth(), h = getHeight();

        // hangszint simítása: gyorsan nyílik, lassabban csukódik
        float l = level;
        shown += (l - shown) * (l > shown ? 0.55f : 0.22f);

        if (stage) {
            c.drawRect(0, 0, w, h, bgPaint);
            for (int i = 0; i < sx.length; i++) {
                float a = 0.25f + 0.75f * Math.abs((float) Math.sin(t * ss[i] + sp[i]));
                starPaint.setAlpha((int) (a * 255));
                float x = sx[i] * w, y = sy[i] * h, r = sr[i] * getResources().getDisplayMetrics().density * 0.7f;
                c.drawCircle(x, y, r, starPaint);
                if (sr[i] > 2.3f) { // nagyobb csillagoknak kis csillogás
                    c.drawRect(x - r * 3, y - r * 0.25f, x + r * 3, y + r * 0.25f, starPaint);
                    c.drawRect(x - r * 0.25f, y - r * 3, x + r * 0.25f, y + r * 3, starPaint);
                }
            }
        }

        // illesztés
        float fit = stage ? 0.86f : 0.97f;
        float s = Math.min(w / IMG_W, h / IMG_H) * fit;
        float drawH = IMG_H * s;
        float baseY = stage ? (h + drawH) / 2f + h * 0.02f : h - (h - drawH) / 2f;

        // mozgás
        float breath = (float) Math.sin(t * 2.0);
        float bob = breath * 0.008f * drawH;
        float sway = (float) Math.sin(t * 0.9) * 1.6f;
        if (shown > 0.05f) { // beszéd közben kicsit bólogat
            bob += (float) Math.sin(t * 11) * 0.006f * drawH * Math.min(1f, shown * 2);
            sway += (float) Math.sin(t * 3.3) * 2.2f * Math.min(1f, shown * 2);
        }
        float jumpY = 0, squash = 0;
        if (jumpStart > 0) {
            float p = (now - jumpStart) / 650f;
            if (p >= 1) jumpStart = -1;
            else {
                jumpY = -(float) Math.sin(p * Math.PI) * 0.16f * drawH;
                if (p < 0.12f) squash = (0.12f - p) * 0.6f;
                if (p > 0.88f) squash = (p - 0.88f) * 0.6f;
            }
        }
        float scaleX = s * (1 - breath * 0.004f + squash);
        float scaleY = s * (1 + breath * 0.008f - squash);

        // szájkocka: ~70 ms-onként frissül, hogy ne remegjen
        if (now - lastFrameChange > 70) {
            lastFrameChange = now;
            if (shown < 0.06f) frame = IDLE_FRAME;
            else {
                int f = shown < 0.28f ? 0 : shown < 0.52f ? 1 : shown < 0.78f ? 2 : 3;
                if (f == frame && rnd.nextFloat() < 0.35f) f = Math.max(0, f - 1); // élőbb hatás
                frame = f;
            }
        }

        // pislogás
        if (now >= nextBlink) {
            blinkEnd = now + 130;
            secondBlink = rnd.nextFloat() < 0.2f ? now + 300 : 0;
            nextBlink = now + 2500 + rnd.nextInt(3500);
        }
        if (secondBlink > 0 && now >= secondBlink) { blinkEnd = now + 120; secondBlink = 0; }
        boolean blinking = now < blinkEnd;

        c.save();
        c.translate(w / 2f, baseY + bob + jumpY);
        c.rotate(sway);
        c.scale(scaleX, scaleY);
        c.translate(-IMG_W / 2f, -IMG_H);
        c.drawBitmap(mouth[frame], 0, 0, bmp);
        if (blinking) c.drawBitmap(eyesClosed, EYE_X, EYE_Y, bmp);
        c.restore();

        postInvalidateOnAnimation();
    }

    /** Igaz, ha a pont a sárkány körülbelüli területére esik (koppintáshoz). */
    public boolean hitsDragon(float x, float y) {
        float s = Math.min(getWidth() / IMG_W, getHeight() / IMG_H) * (stage ? 0.86f : 0.97f);
        float dw = IMG_W * s, dh = IMG_H * s;
        float left = (getWidth() - dw) / 2f, top = (getHeight() - dh) / 2f;
        return x > left && x < left + dw && y > top && y < top + dh;
    }
}
