package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * A kis sárkány: lélegzik, pislog, a hangra mozgatja a száját,
 * koppintásra örül, dupla koppintásra almát eszik, csendben elalszik.
 */
public class MuseView extends View {

    private static final float IMG_W = 1024f, IMG_H = 1024f;
    private static final float MOUTH_X = 429f, MOUTH_Y = 408f;
    private static final float BLINK_X = 289f, BLINK_Y = 202f;
    // szárnyak helye és forgáspontja (a test felőli vég)
    private static final float WL_X = 67f, WL_Y = 497f, WL_PX = 462f, WL_PY = 555f;
    private static final float WR_X = 560f, WR_Y = 493f, WR_PX = 561f, WR_PY = 551f;
    private static final int IDLE_FRAME = 2; // alap, mosolygós száj

    static final int IDLE = 0, WAVE = 1, HAPPY = 2, EAT = 3, SLEEP = 4;

    private static final long SLEEP_AFTER_MS = 4 * 60_000; // ennyi csend után szundít el

    private final Bitmap[] poses = new Bitmap[5];
    private final Bitmap[] mouth = new Bitmap[4];
    private final Bitmap blinkPatch, wingL, wingR;
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Random rnd = new Random();

    private final boolean stage; // true: teljes képernyő csillagokkal, false: lebegő
    private final long start = SystemClock.uptimeMillis();

    private volatile float level;
    private float shown;
    private int frame = IDLE_FRAME;
    private long lastFrameChange;
    private long nextBlink, blinkEnd, secondBlink;
    private long jumpStart = -1;

    private int pose = IDLE, prevPose = IDLE;
    private long poseSince, poseUntil; // poseUntil: ekkor tér vissza alapba (0 = marad)
    private long lastActivity;
    private long lastTap;
    private long nextWave;
    private long flapStart = -1, nextFlap;

    private float[] sx, sy, sr, sp, ss;

    public MuseView(Context c, boolean stage) {
        super(c);
        this.stage = stage;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        int[] p = {R.drawable.muse_body, R.drawable.muse_wave, R.drawable.muse_happy, R.drawable.muse_eat, R.drawable.muse_sleep};
        for (int i = 0; i < 5; i++) poses[i] = BitmapFactory.decodeResource(getResources(), p[i], o);
        int[] m = {R.drawable.muse_mouth0, R.drawable.muse_mouth1, R.drawable.muse_mouth2, R.drawable.muse_mouth3};
        for (int i = 0; i < 4; i++) mouth[i] = BitmapFactory.decodeResource(getResources(), m[i], o);
        blinkPatch = BitmapFactory.decodeResource(getResources(), R.drawable.muse_blink, o);
        wingL = BitmapFactory.decodeResource(getResources(), R.drawable.muse_wing_l, o);
        wingR = BitmapFactory.decodeResource(getResources(), R.drawable.muse_wing_r, o);
        nextFlap = start + 4000;

        nextBlink = start + 1500;
        lastActivity = start;
        nextWave = start + 25_000 + rnd.nextInt(20_000);
        poseSince = start - 1000;
        starPaint.setColor(0xFFFFF4D6);
        zPaint.setColor(0xFFE9DDFF);
        zPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        zPaint.setTextSize(70);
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

    public void jump() { jumpStart = SystemClock.uptimeMillis(); flap(); }

    private void flap() { flapStart = SystemClock.uptimeMillis(); }

    /** Koppintás: egyszer = örül és ugrik, gyorsan kétszer = almát eszik. */
    public void tap() {
        long now = SystemClock.uptimeMillis();
        lastActivity = now;
        if (pose == SLEEP) { setPose(WAVE, 1600); flap(); return; }
        if (now - lastTap < 350) { setPose(EAT, 2600); lastTap = 0; return; }
        lastTap = now;
        setPose(HAPPY, 1300);
        jump();
    }

    private void setPose(int p, long durationMs) {
        long now = SystemClock.uptimeMillis();
        if (p != pose) { prevPose = pose; pose = p; poseSince = now; }
        poseUntil = durationMs > 0 ? now + durationMs : 0;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (stage) bgPaint.setShader(new LinearGradient(0, 0, 0, h, 0xFF1D1640, 0xFF3D2A6B, Shader.TileMode.CLAMP));
    }

    private float zoom = 1f;

    public void setZoom(float z) { zoom = z; }

    // A sárkány tényleges területe a képen (szárnyakkal, minden pózban), ehhez igazítjuk a méretet.
    private static final float CX0 = 60f, CY0 = 55f, CX1 = 962f, CY1 = 1000f;
    private static final float CW = CX1 - CX0, CH = CY1 - CY0;

    private float scale(int w, int h) { return Math.min(w / CW, h / CH) * 0.98f * zoom; }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float t = (now - start) / 1000f;
        int w = getWidth(), h = getHeight();

        float l = level;
        shown += (l - shown) * (l > shown ? 0.55f : 0.22f);
        boolean talking = shown > 0.06f;

        // --- viselkedés
        if (talking) {
            lastActivity = now;
            if (pose == SLEEP) { setPose(WAVE, 1500); flap(); }      // felébred és integet
            else if (pose == HAPPY || pose == EAT) setPose(IDLE, 0); // beszédhez az alap póz kell
        }
        if (poseUntil > 0 && now >= poseUntil) {
            if (pose == SLEEP) { setPose(WAVE, 1600); flap(); lastActivity = now; } // magától felébred
            else setPose(IDLE, 0);
        }
        if (pose == IDLE && !talking && now - lastActivity > SLEEP_AFTER_MS) {
            setPose(SLEEP, 25_000 + rnd.nextInt(20_000)); // csak egy rövid szundi
        }
        if (pose == IDLE && !talking && now >= nextWave) {
            setPose(WAVE, 1500);
            nextWave = now + 25_000 + rnd.nextInt(25_000);
        }
        if (pose == IDLE && now >= nextFlap) {
            flap();
            nextFlap = now + 7000 + rnd.nextInt(9000);
        }

        // szárnycsapás szöge (fokban; pozitív = szárnyvég fel)
        wingAngle = (float) Math.sin(t * 1.4) * 2.5f;
        if (talking) wingAngle += (float) Math.sin(t * 7) * 3f * Math.min(1f, shown * 2);
        if (flapStart > 0) {
            float fp = (now - flapStart) / 900f;
            if (fp >= 1) flapStart = -1;
            else wingAngle += (float) Math.sin(fp * Math.PI * 6) * 14f * (1 - fp);
        }

        if (stage) drawSky(c, t, w, h);

        float s = scale(w, h);
        float drawH = CH * s;
        float baseY = h - (h - drawH) / 2f;

        boolean sleeping = pose == SLEEP;
        float breath = (float) Math.sin(t * (sleeping ? 1.1 : 2.0));
        float bob = breath * (sleeping ? 0.004f : 0.008f) * drawH;
        float sway = sleeping ? 0 : (float) Math.sin(t * 0.9) * 1.6f;
        if (talking) {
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
        float breathAmt = sleeping ? 0.014f : 0.008f;
        float scaleX = s * (1 - breath * breathAmt * 0.5f + squash);
        float scaleY = s * (1 + breath * breathAmt - squash);

        // száj
        if (now - lastFrameChange > 70) {
            lastFrameChange = now;
            if (!talking) frame = IDLE_FRAME;
            else {
                // hangerő szerint: csukott < alap < félig nyitott < nagyon nyitott
                int[] order = {0, 2, 1, 3};
                int step = shown < 0.25f ? 0 : shown < 0.5f ? 1 : shown < 0.75f ? 2 : 3;
                if (order[step] == frame && rnd.nextFloat() < 0.35f) step = Math.max(0, step - 1);
                frame = order[step];
            }
        }

        // pislogás
        if (now >= nextBlink) {
            blinkEnd = now + 140;
            secondBlink = rnd.nextFloat() < 0.2f ? now + 320 : 0;
            nextBlink = now + 2500 + rnd.nextInt(3500);
        }
        if (secondBlink > 0 && now >= secondBlink) { blinkEnd = now + 130; secondBlink = 0; }
        boolean blinking = now < blinkEnd;

        c.save();
        c.translate(w / 2f, baseY + bob + jumpY);
        c.rotate(sway);
        c.scale(scaleX, scaleY);
        c.translate(-(CX0 + CX1) / 2f, -CY1);

        // pózváltás áttűnéssel
        float k = Math.min(1f, (now - poseSince) / 260f);
        if (k < 1f) {
            drawPose(c, prevPose, false, false);
            c.saveLayerAlpha(0, 0, IMG_W, IMG_H, (int) (k * 255));
            drawPose(c, pose, blinking, true);
            c.restore();
        } else {
            drawPose(c, pose, blinking, true);
        }
        if (sleeping) drawZzz(c, t);
        c.restore();

        postInvalidateOnAnimation();
    }

    private float wingAngle;

    private void drawPose(Canvas c, int p, boolean blinking, boolean current) {
        if (p != IDLE) { c.drawBitmap(poses[p], 0, 0, bmp); return; }
        // szárnyak a test mögött, a vállnál forognak
        c.save(); c.rotate(wingAngle, WL_PX, WL_PY); c.drawBitmap(wingL, WL_X, WL_Y, bmp); c.restore();
        c.save(); c.rotate(-wingAngle, WR_PX, WR_PY); c.drawBitmap(wingR, WR_X, WR_Y, bmp); c.restore();
        c.drawBitmap(poses[IDLE], 0, 0, bmp);
        c.drawBitmap(mouth[current ? frame : IDLE_FRAME], MOUTH_X, MOUTH_Y, bmp);
        if (current && blinking) c.drawBitmap(blinkPatch, BLINK_X, BLINK_Y, bmp);
    }

    private void drawZzz(Canvas c, float t) {
        for (int i = 0; i < 3; i++) {
            float ph = ((t * 0.35f) + i / 3f) % 1f;
            float x = 720 + ph * 130 + (float) Math.sin(ph * 6 + i) * 12;
            float y = 220 - ph * 190;
            zPaint.setTextSize(40 + ph * 50);
            zPaint.setAlpha((int) (255 * Math.sin(ph * Math.PI)));
            c.drawText("z", x, y, zPaint);
        }
    }

    private void drawSky(Canvas c, float t, int w, int h) {
        c.drawRect(0, 0, w, h, bgPaint);
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < sx.length; i++) {
            float a = 0.25f + 0.75f * Math.abs((float) Math.sin(t * ss[i] + sp[i]));
            starPaint.setAlpha((int) (a * 255));
            float x = sx[i] * w, y = sy[i] * h, r = sr[i] * d * 0.7f;
            c.drawCircle(x, y, r, starPaint);
            if (sr[i] > 2.3f) {
                c.drawRect(x - r * 3, y - r * 0.25f, x + r * 3, y + r * 0.25f, starPaint);
                c.drawRect(x - r * 0.25f, y - r * 3, x + r * 0.25f, y + r * 3, starPaint);
            }
        }
    }

    /** Igaz, ha a pont a sárkány körülbelüli területére esik. */
    public boolean hitsDragon(float x, float y) {
        float s = scale(getWidth(), getHeight());
        float dw = CW * s, dh = CH * s;
        float left = (getWidth() - dw) / 2f, top = (getHeight() - dh) / 2f;
        return x > left && x < left + dw && y > top && y < top + dh;
    }
}
