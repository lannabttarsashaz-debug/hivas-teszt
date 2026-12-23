package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * A kis sárkány: lélegzik, pislog, csapkod a szárnyával, néha integet,
 * koppintásra valami aranyosat csinál, dupla koppintásra almát eszik,
 * hosszú csend után rövid időre elszundít.
 */
public class MuseView extends View {

    private static final float IMG_W = 1024f, IMG_H = 1024f;
    private static final float MOUTH_X = 429f, MOUTH_Y = 408f;
    private static final float BLINK_X = 289f, BLINK_Y = 202f;
    // szárnyak helye és forgáspontja (a test felőli vég)
    private static final float WL_X = 67f, WL_Y = 497f, WL_PX = 462f, WL_PY = 555f;
    private static final float WR_X = 560f, WR_Y = 493f, WR_PX = 561f, WR_PY = 551f;
    // fontos pontok a képen
    private static final float MOUTH_CX = 583f, MOUTH_CY = 505f;
    private static final float NOSE_X = 578f, NOSE_Y = 422f;
    private static final float HORN_X = 678f, HORN_Y = 78f;
    private static final int IDLE_FRAME = 2; // alap, mosolygós száj

    static final int IDLE = 0, WAVE = 1, HAPPY = 2, EAT = 3, SLEEP = 4;

    // aranyos mozdulatok
    static final int A_NONE = 0, A_JUMP = 1, A_HEARTS = 2, A_DANCE = 3, A_SPIN = 4, A_FLY = 5,
            A_BUBBLES = 6, A_STARS = 7, A_SNEEZE = 8, A_RAINBOW = 9, A_SNOW = 10, A_BUTTERFLY = 11,
            // kockajáték: gondolkodik, dob, nagyon örül (konfetti), hoppá (fejrázás), bólint (számolás)
            A_THINK = 12, A_THROW = 13, A_CHEER = 14, A_OOPS = 15, A_NOD = 16;
    private static final long[] DUR = {0, 1300, 3200, 3600, 1500, 4300, 4000, 2400, 2500, 4200, 7000, 6500,
            2600, 900, 2600, 1700, 450};

    private static final long SLEEP_AFTER_MS = 4 * 60_000; // ennyi csend után szundít el

    private final Bitmap[] poses = new Bitmap[5];
    private final Bitmap[] mouth = new Bitmap[4];
    private final Bitmap blinkPatch, wingL, wingR;
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Path heart = new Path(), star = new Path();
    private final RectF oval = new RectF();
    private final Random rnd = new Random();

    private final boolean stage;
    private final long start = SystemClock.uptimeMillis();

    private long nextBlink, blinkEnd, secondBlink;
    private long jumpStart = -1;

    private int pose = IDLE, prevPose = IDLE;
    private long poseSince, poseUntil; // poseUntil: ekkor tér vissza alapba (0 = marad)
    private long lastActivity;
    private long lastTap;
    private long nextIdleAct;
    private long flapStart = -1, nextFlap;

    private int act = A_NONE, lastAct = A_NONE;
    private boolean dancing;          // folyamatos tánc a gombbal
    private long danceStart, danceStop = -1;
    private long actStart;
    private float seed;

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
        nextIdleAct = start + 20_000 + rnd.nextInt(15_000);
        poseSince = start - 1000;
        starPaint.setColor(0xFFFFF4D6);
        zPaint.setColor(0xFFE9DDFF);
        zPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        fxStroke.setStyle(Paint.Style.STROKE);
        fxStroke.setStrokeCap(Paint.Cap.ROUND);
        fxText.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        fxText.setTextAlign(Paint.Align.CENTER);

        heart.moveTo(0, 0.38f);
        heart.cubicTo(-0.62f, -0.02f, -0.5f, -0.6f, 0f, -0.25f);
        heart.cubicTo(0.5f, -0.6f, 0.62f, -0.02f, 0f, 0.38f);
        heart.close();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            float r = i % 2 == 0 ? 1f : 0.45f;
            float x = (float) (Math.cos(a) * r), y = (float) (Math.sin(a) * r);
            if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
        }
        star.close();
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

    // ------------------------------------------------------------ irányítás

    public void jump() { jumpStart = SystemClock.uptimeMillis(); flap(); }

    private boolean sleepLocked; // holdgombbal altatva: csak a holdgomb ébreszti fel

    /** Holdgomb a kék nézetben: elalszik, újra megnyomva felébred. Visszaadja, hogy alszik-e. */
    public boolean toggleSleep() {
        if (sleepLocked) {
            sleepLocked = false;
            lastActivity = SystemClock.uptimeMillis();
            setPose(WAVE, 1600);
            flap();
            return false;
        }
        goToSleep();
        sleepLocked = true;
        return true;
    }

    public boolean isSleepLocked() { return sleepLocked; }

    /** Megeszik egy almát. */
    public void eat() {
        if (sleepLocked) return;
        if (dancing) { dancing = false; danceStop = -1; }
        act = A_NONE; jumpStart = -1;
        lastActivity = SystemClock.uptimeMillis();
        setPose(EAT, 2600);
    }

    /** Elalszik, amíg valami fel nem ébreszti. */
    public void goToSleep() {
        dancing = false;
        danceStop = -1;
        act = A_NONE;
        jumpStart = -1;
        setPose(SLEEP, 0);
    }

    /** Táncgomb: be/ki. Visszaadja, hogy most táncol-e. */
    public boolean toggleDance() {
        long now = SystemClock.uptimeMillis();
        sleepLocked = false;
        lastActivity = now;
        if (!dancing || danceStop > 0) { // ki van kapcsolva, vagy épp most állt le
            dancing = true;
            danceStart = now;
            danceStop = -1;
            act = A_NONE;
            jumpStart = -1;
            setPose(IDLE, 0);
        } else {
            danceStop = now; // kecsesen abbahagyja
        }
        return danceStop < 0;
    }

    private void flap() { flapStart = SystemClock.uptimeMillis(); }

    /** Koppintás: egyszer = valami aranyos mozdulat, gyorsan kétszer = almát eszik. */
    public void tap() {
        long now = SystemClock.uptimeMillis();
        lastActivity = now;
        if (sleepLocked) return; // holdgombbal altatva: a koppintás nem ébreszti fel
        if (dancing) return; // tánc közben a gombbal lehet megállítani
        if (pose == SLEEP) { setPose(WAVE, 1600); flap(); return; }
        if (now - lastTap < 350) {
            act = A_NONE; jumpStart = -1;
            setPose(EAT, 2600);
            lastTap = 0;
            return;
        }
        lastTap = now;
        startAction(randomAction());
    }

    /** Egy adott mozdulat elindítása kívülről. */
    public void doAction(int a) {
        sleepLocked = false;
        if (dancing) { dancing = false; danceStop = -1; }
        if (pose == SLEEP) setPose(IDLE, 0);
        startAction(a);
    }

    /** Örül egy kicsit (vagy integet). */
    public void cheer(boolean wave) {
        sleepLocked = false;
        if (dancing) { dancing = false; danceStop = -1; }
        act = A_NONE; jumpStart = -1;
        setPose(wave ? WAVE : HAPPY, 1800);
        flap();
    }

    /** A sárkánykép egy pontja (1024×1024-es képen) hol van a képernyőn (a nézeten belül). */
    public float[] toView(float ix, float iy) {
        int w = getWidth(), h = getHeight();
        float s = scale(w, h);
        float baseY = h - (h - CH * s) / 2f;
        return new float[]{w / 2f + (ix - (CX0 + CX1) / 2f) * s, baseY + (iy - CY1) * s, s};
    }

    private int randomAction() {
        int a;
        do { a = 1 + rnd.nextInt(11); } while (a == lastAct);
        return a;
    }

    private void startAction(int a) {
        long now = SystemClock.uptimeMillis();
        act = a; lastAct = a; actStart = now; seed = rnd.nextFloat() * 100f;
        lastActivity = now;
        switch (a) {
            case A_JUMP: setPose(HAPPY, 1300); jump(); break;
            case A_HEARTS:
            case A_STARS:
            case A_RAINBOW: setPose(HAPPY, DUR[a]); break;
            case A_SNOW: setPose(HAPPY, 1500); break;
            case A_CHEER: setPose(HAPPY, DUR[a]); break;
            default: setPose(IDLE, 0);
        }
        if (a == A_STARS || a == A_SPIN || a == A_THROW || a == A_CHEER) flap();
    }

    private void setPose(int p, long durationMs) {
        long now = SystemClock.uptimeMillis();
        if (p != pose) { prevPose = pose; pose = p; poseSince = now; }
        poseUntil = durationMs > 0 ? now + durationMs : 0;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        updateShader();
    }

    private void updateShader() {
        int h = getHeight();
        if (stage && h > 0) bgPaint.setShader(new LinearGradient(0, 0, 0, h, 0xFF1D1640, 0xFF3D2A6B, Shader.TileMode.CLAMP));
    }

    // A sárkány tényleges területe a képen (szárnyakkal, minden pózban), ehhez igazítjuk a méretet.
    private static final float CX0 = 60f, CY0 = 55f, CX1 = 962f, CY1 = 1000f;
    private static final float CW = CX1 - CX0, CH = CY1 - CY0;

    private float scale(int w, int h) { return Math.min(w / CW, h / CH) * 0.98f; }

    // ------------------------------------------------------------ rajzolás

    // a mozdulatok által számolt eltolások (egy képkockára)
    private float aX, aY, aRot, aSX, aSY, aWing;
    private int aMouth;
    private boolean aEyes;

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float t = (now - start) / 1000f;
        int w = getWidth(), h = getHeight();
        c.save();

        // --- viselkedés
        if (poseUntil > 0 && now >= poseUntil && !sleepLocked) {
            if (pose == SLEEP) { setPose(WAVE, 1600); flap(); lastActivity = now; } // magától felébred
            else setPose(IDLE, 0);
        }
        float p = act == A_NONE ? 0 : (now - actStart) / (float) DUR[act];
        if (act != A_NONE && p >= 1) { act = A_NONE; p = 0; }
        if (dancing && danceStop > 0 && now - danceStop > 450) { dancing = false; danceStop = -1; lastActivity = now; }
        boolean busy = act != A_NONE || pose != IDLE || dancing;
        if (!busy && now - lastActivity > SLEEP_AFTER_MS) {
            setPose(SLEEP, 25_000 + rnd.nextInt(20_000)); // csak egy rövid szundi
        }
        if (!busy && now >= nextIdleAct) { // magától is csinál néha valamit
            long keep = lastActivity; // a magától csinált mozdulat nem számít simogatásnak, így elalhat
            if (rnd.nextFloat() < 0.35f) setPose(WAVE, 1500); else startAction(randomAction());
            lastActivity = keep;
            nextIdleAct = now + 25_000 + rnd.nextInt(25_000);
        }
        if (!busy && now >= nextFlap) {
            flap();
            nextFlap = now + 7000 + rnd.nextInt(9000);
        }

        computeAction(p, t);
        if (dancing) computeDance(now);

        // szárnycsapás szöge (fokban; pozitív = szárnyvég fel)
        wingAngle = (float) Math.sin(t * 1.4) * 2.5f + aWing;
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
        float jumpY = 0, squash = 0;
        if (jumpStart > 0) {
            float jp = (now - jumpStart) / 650f;
            if (jp >= 1) jumpStart = -1;
            else {
                jumpY = -(float) Math.sin(jp * Math.PI) * 0.16f * drawH;
                if (jp < 0.12f) squash = (0.12f - jp) * 0.6f;
                if (jp > 0.88f) squash = (jp - 0.88f) * 0.6f;
            }
        }
        float breathAmt = sleeping ? 0.014f : 0.008f;
        float scaleX = s * (1 - breath * breathAmt * 0.5f + squash) * aSX;
        float scaleY = s * (1 + breath * breathAmt - squash) * aSY;

        // pislogás
        if (now >= nextBlink) {
            blinkEnd = now + 140;
            secondBlink = rnd.nextFloat() < 0.2f ? now + 320 : 0;
            nextBlink = now + 2500 + rnd.nextInt(3500);
        }
        if (secondBlink > 0 && now >= secondBlink) { blinkEnd = now + 130; secondBlink = 0; }
        boolean blinking = now < blinkEnd || aEyes;

        if (act == A_FLY) drawFlyShadow(c, p, w, baseY, drawH, s);

        c.save();
        c.translate(w / 2f + aX * drawH, baseY + bob + jumpY + aY * drawH);
        c.rotate(sway + aRot);
        c.scale(scaleX, scaleY);
        c.translate(-(CX0 + CX1) / 2f, -CY1);

        if (act == A_RAINBOW) drawRainbow(c, p);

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
        drawHeld(c, t);
        drawFront(c, p, t);
        if (dancing) drawNotesLoop(c, now);
        c.restore();

        if (act == A_SNOW) drawSnow(c, p, t, w, h);

        c.restore();
        postInvalidateOnAnimation();
    }

    // ------------------------------------------------------------ ajándék a kezében

    private Bitmap held;
    private boolean heldFramed;
    private final RectF heldRect = new RectF();
    private final Paint heldPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    /** Egy ajándékot tart, ami minden mozdulatnál vele mozog (null = leteszi). A jelenetképek fehér keretet kapnak. */
    public void setHeld(Bitmap b, boolean framed) { held = b; heldFramed = framed; invalidate(); }

    /** A nézet egy pontja a tartott ajándékon van-e. */
    public boolean hitsHeld(float x, float y) {
        if (held == null) return false;
        float[] a = toView(heldRect.left, heldRect.top), b = toView(heldRect.right, heldRect.bottom);
        return x >= a[0] && x <= b[0] && y >= a[1] && y <= b[1];
    }

    private void drawHeld(Canvas c, float t) {
        if (held == null) return;
        float k = (heldFramed ? 360f : 400f) / Math.max(held.getWidth(), held.getHeight());
        float hw = held.getWidth() * k / 2, hh = held.getHeight() * k / 2, x = 770, y = 760;
        heldRect.set(x - hw, y - hh, x + hw, y + hh);
        c.save();
        c.rotate((float) Math.sin(t * 1.7) * 4 + (heldFramed ? 5 : 0), x, y);
        if (heldFramed) {
            heldPaint.setColor(0xFFFFFFFF);
            c.drawRoundRect(x - hw - 14, y - hh - 14, x + hw + 14, y + hh + 14, 22, 22, heldPaint);
        }
        heldPaint.setColor(0xFFFFFFFF);
        c.drawBitmap(held, null, heldRect, heldPaint);
        c.restore();
    }

    private static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    private static float ease(float v) { v = clamp01(v); return v * v * (3 - 2 * v); }

    /** 0..1 közötti ál-véletlen szám, mozdulatonként állandó. */
    private float r(int i, int k) {
        double v = Math.sin(i * 12.9898 + k * 78.233 + seed) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /** Be- és kiúszás a mozdulat elején és végén. */
    private static float env(float p, float in, float out) {
        return Math.min(clamp01(p / in), clamp01((1 - p) / out));
    }

    private void computeAction(float p, float t) {
        aX = 0; aY = 0; aRot = 0; aSX = 1; aSY = 1; aWing = 0; aMouth = -1; aEyes = false;
        switch (act) {
            case A_HEARTS:
                aY = -Math.abs((float) Math.sin(p * Math.PI * 4)) * 0.02f * env(p, 0.05f, 0.3f);
                break;
            case A_DANCE: {
                float e = env(p, 0.08f, 0.1f), b = p * 8;
                float s = (float) Math.sin(Math.PI * b);
                aY = -Math.abs(s) * 0.05f * e;
                aRot = 7 * s * e;
                aX = 0.03f * s * e;
                aWing = 12 * Math.abs(s) * e;
                aMouth = ((int) b) % 2 == 0 ? 3 : 2;
                break;
            }
            case A_SPIN: {
                aY = -(float) Math.sin(p * Math.PI) * 0.22f;
                aSX = (float) Math.cos(2 * Math.PI * ease(p));
                if (Math.abs(aSX) < 0.05f) aSX = aSX < 0 ? -0.05f : 0.05f;
                if (p > 0.9f) aSY = 1 - (p - 0.9f) * 0.8f;
                aMouth = 3;
                break;
            }
            case A_FLY: {
                float up = p < 0.25f ? ease(p / 0.25f) : p > 0.8f ? 1 - ease((p - 0.8f) / 0.17f) : 1;
                aY = -up * 0.28f - (float) Math.sin(t * 4) * 0.02f * up;
                aX = (float) Math.sin(t * 1.6) * 0.04f * up;
                aRot = (float) Math.sin(t * 1.6 + 1) * 4 * up;
                float flapAmp = p < 0.97f ? 1 : 0;
                aWing = (float) Math.sin(t * 22) * 22 * flapAmp + 6 * flapAmp;
                if (p > 0.95f) aSY = 1 - (float) Math.sin((p - 0.95f) / 0.05f * Math.PI) * 0.08f;
                aMouth = 3;
                break;
            }
            case A_BUBBLES:
                aMouth = p < 0.85f ? 1 : -1;
                aRot = (float) Math.sin(p * Math.PI * 6) * 1.5f;
                break;
            case A_STARS: {
                float pop = (float) Math.sin(clamp01(p / 0.35f) * Math.PI);
                aSX = aSY = 1 + 0.07f * pop;
                aY = -0.04f * pop;
                break;
            }
            case A_SNEEZE: {
                if (p < 0.45f) {                     // levegőt vesz: hátradől
                    float e = ease(p / 0.45f);
                    aRot = -6 * e; aSY = 1 + 0.03f * e; aY = -0.01f * e;
                    aMouth = 3;
                    aEyes = p > 0.25f;
                } else {                             // hapci!
                    float q = (p - 0.45f) / 0.55f;
                    aRot = 9 * (float) Math.exp(-q * 6) * (float) Math.cos(q * 18);
                    aSY = 1 - 0.05f * (float) Math.exp(-q * 8);
                    aMouth = q < 0.25f ? 0 : -1;
                    aEyes = q < 0.2f;
                }
                break;
            }
            case A_RAINBOW:
                aY = -0.015f * (float) Math.sin(p * Math.PI);
                break;
            case A_THINK: { // fejét billegeti, gondolkodik
                float e = env(p, 0.15f, 0.2f);
                aRot = -6 * e + (float) Math.sin(p * Math.PI * 4) * 2.5f * e;
                aX = -0.01f * e;
                aMouth = 0;
                break;
            }
            case A_THROW: { // hátradől, aztán előre lendül és eldobja a kockát
                if (p < 0.45f) { float e = ease(p / 0.45f); aRot = -9 * e; aY = -0.02f * e; aSY = 1 + 0.03f * e; }
                else { float q = (p - 0.45f) / 0.55f; aRot = -9 + 21 * ease(Math.min(1, q * 2.2f)) - 12 * ease(Math.max(0, q * 2.2f - 1.2f)); aX = 0.03f * (float) Math.sin(q * Math.PI); aWing = 16 * (float) Math.sin(q * Math.PI); aMouth = 3; }
                break;
            }
            case A_CHEER: { // három nagy ugrás örömében
                float e = env(p, 0.05f, 0.1f);
                aY = -Math.abs((float) Math.sin(p * Math.PI * 3)) * 0.13f * e;
                aRot = (float) Math.sin(p * Math.PI * 3) * 4 * e;
                aWing = 18 * Math.abs((float) Math.sin(p * Math.PI * 6)) * e;
                break;
            }
            case A_OOPS: { // fejrázás: hoppá
                float e = env(p, 0.1f, 0.25f);
                aRot = (float) Math.sin(p * Math.PI * 7) * 7 * e;
                aMouth = 1;
                aEyes = p > 0.15f && p < 0.3f;
                break;
            }
            case A_NOD: { // kis bólintás számolás közben
                float q = (float) Math.sin(p * Math.PI);
                aY = 0.012f * q; aSY = 1 - 0.03f * q; aRot = 3 * q; aMouth = 2;
                break;
            }
            case A_BUTTERFLY:
                // a pillangó leszállásakor kicsit felnéz és örül
                if (p > 0.33f && p < 0.62f) aRot = -2.5f * (float) Math.sin((p - 0.33f) / 0.29f * Math.PI);
                break;
        }
    }

    private float danceEnv(long now) {
        float e = Math.min(1f, (now - danceStart) / 350f);
        if (danceStop > 0) e *= clamp01(1 - (now - danceStop) / 450f);
        return e;
    }

    private void computeDance(long now) {
        float e = danceEnv(now);
        float b = (now - danceStart) / 450f; // ütemek
        float s = (float) Math.sin(Math.PI * b);
        aY = -Math.abs(s) * 0.05f * e;
        aRot = 7 * s * e;
        aX = 0.03f * s * e;
        aWing = 12 * Math.abs(s) * e;
        aMouth = e > 0.5f ? (((int) b) % 2 == 0 ? 3 : 2) : -1;
        // minden 8. ütemben egy kis pörgés a móka kedvéért
        int bar = (int) (b / 8);
        float inBar = b - bar * 8;
        if (bar % 2 == 1 && inBar >= 6 && inBar < 8 && danceStop < 0) {
            float q = (inBar - 6) / 2f;
            aSX = (float) Math.cos(2 * Math.PI * ease(q));
            if (Math.abs(aSX) < 0.05f) aSX = aSX < 0 ? -0.05f : 0.05f;
            aY -= (float) Math.sin(q * Math.PI) * 0.12f;
        }
    }

    private void drawNotesLoop(Canvas c, long now) {
        String[] n = {"♪", "♫", "♪", "♬"};
        int[] cols = {0xFFFFD45A, 0xFF7FE3D6, 0xFFFF8FB8, 0xFFE9DDFF};
        float e = danceEnv(now);
        float el = (now - danceStart) / 1000f;
        for (int i = 0; i < 8; i++) {
            float q = (el / 1.6f + i / 8f) % 1f;
            boolean left = i % 2 == 0;
            float x = (left ? 240 : 800) + (left ? -1 : 1) * q * 90 + (float) Math.sin(q * 8 + i) * 25;
            float y = 360 - q * 320;
            fxText.setTextSize(70 + (i % 3) * 14);
            fxText.setColor(cols[i % 4]);
            fxText.setAlpha((int) (255 * e * Math.min(1, Math.min(q * 5, (1 - q) * 3))));
            c.save();
            c.rotate((float) Math.sin(q * 6 + i) * 15, x, y);
            c.drawText(n[i % 4], x, y, fxText);
            c.restore();
        }
    }

    private float wingAngle;

    private void drawPose(Canvas c, int p, boolean blinking, boolean current) {
        if (p != IDLE) { c.drawBitmap(poses[p], 0, 0, bmp); return; }
        // szárnyak a test mögött, a vállnál forognak
        c.save(); c.rotate(wingAngle, WL_PX, WL_PY); c.drawBitmap(wingL, WL_X, WL_Y, bmp); c.restore();
        c.save(); c.rotate(-wingAngle, WR_PX, WR_PY); c.drawBitmap(wingR, WR_X, WR_Y, bmp); c.restore();
        c.drawBitmap(poses[IDLE], 0, 0, bmp);
        int m = current && aMouth >= 0 ? aMouth : IDLE_FRAME;
        c.drawBitmap(mouth[m], MOUTH_X, MOUTH_Y, bmp);
        if (current && blinking) c.drawBitmap(blinkPatch, BLINK_X, BLINK_Y, bmp);
    }

    // ------------------------------------------------------------ effektek

    private void drawFront(Canvas c, float p, float t) {
        switch (act) {
            case A_HEARTS: drawHearts(c, p, t); break;
            case A_DANCE: drawNotes(c, p, t); break;
            case A_SPIN: drawSpinSparkles(c, p); break;
            case A_BUBBLES: drawBubbles(c, p, t); break;
            case A_STARS: drawStarBurst(c, p); break;
            case A_SNEEZE: drawSneeze(c, p); break;
            case A_BUTTERFLY: drawButterflyPath(c, p, t); break;
            case A_THINK: drawQuestion(c, p, t); break;
            case A_CHEER: drawConfetti(c, p); break;
            case A_OOPS: drawDrop(c, p); break;
        }
    }

    private void drawQuestion(Canvas c, float p, float t) {
        float e = env(p, 0.12f, 0.2f);
        for (int i = 0; i < 3; i++) {
            float q = (p * 1.4f + i * 0.33f) % 1f;
            float x = 790 + i * 55 + (float) Math.sin(q * 6 + i) * 12;
            float y = 260 - q * 170;
            fxText.setTextSize(80 + i * 22);
            fxText.setColor(i == 1 ? 0xFF2E9C8F : 0xFFE0A93A);
            fxText.setAlpha((int) (255 * e * Math.min(1, Math.min(q * 4, (1 - q) * 3))));
            c.drawText("?", x, y, fxText);
        }
    }

    private void drawConfetti(Canvas c, float p) {
        int[] cols = {0xFFFF6FA5, 0xFFFFD45A, 0xFF5BC8B8, 0xFF9B7BFF, 0xFFFF9F43, 0xFF7FE3D6};
        for (int i = 0; i < 36; i++) {
            float st = r(i, 7) * 0.25f;
            float q = (p - st) / 0.75f;
            if (q <= 0 || q >= 1) continue;
            double a = -Math.PI / 2 + (r(i, 1) - 0.5f) * 2.6f;
            float sp = 420 + r(i, 2) * 380;
            float x = 511 + (float) Math.cos(a) * sp * q;
            float y = 330 + (float) Math.sin(a) * sp * q + 620 * q * q;
            fx.setColor(cols[i % cols.length]);
            fx.setAlpha((int) (255 * Math.min(1, (1 - q) * 3)));
            c.save();
            c.translate(x, y);
            c.rotate(q * 720 * (r(i, 3) - 0.5f) * 2);
            c.drawRect(-14, -7, 14, 7, fx);
            c.restore();
        }
    }

    private void drawDrop(Canvas c, float p) {
        float e = env(p, 0.15f, 0.3f);
        float y = 230 + p * 70;
        fx.setColor(0xFF7FC8F0);
        fx.setAlpha((int) (220 * e));
        c.drawCircle(270, y, 26, fx);
        Path d = new Path();
        d.moveTo(270, y - 62); d.lineTo(247, y - 10); d.lineTo(293, y - 10); d.close();
        c.drawPath(d, fx);
        fx.setColor(0xFFFFFFFF);
        fx.setAlpha((int) (200 * e));
        c.drawCircle(262, y - 6, 7, fx);
    }

    private void drawShape(Canvas c, Path shape, float x, float y, float size, float rot, int color, int alpha) {
        c.save();
        c.translate(x, y);
        c.rotate(rot);
        c.scale(size, size);
        fx.setColor(color);
        fx.setAlpha(alpha);
        c.drawPath(shape, fx);
        c.restore();
    }

    private void drawHearts(Canvas c, float p, float t) {
        int[] cols = {0xFFFF6FA5, 0xFFFF8FB8, 0xFFFF4F8B, 0xFFFFB3CE};
        for (int i = 0; i < 9; i++) {
            float st = i * 0.075f, life = 0.5f;
            float q = (p - st) / life;
            if (q <= 0 || q >= 1) continue;
            float x0 = 330 + r(i, 1) * 480;
            float x = x0 + (float) Math.sin(q * 6 + i) * 30;
            float y = 330 - q * 360;
            float size = 34 + 30 * ease(q * 2) + r(i, 2) * 14;
            int a = (int) (255 * Math.min(1, Math.min(q * 5, (1 - q) * 3)));
            drawShape(c, heart, x, y, size, (float) Math.sin(q * 5 + i) * 15, cols[i % 4], a);
        }
    }

    private void drawNotes(Canvas c, float p, float t) {
        String[] n = {"♪", "♫", "♪", "♬"};
        int[] cols = {0xFFFFD45A, 0xFF7FE3D6, 0xFFFF8FB8, 0xFFE9DDFF};
        for (int i = 0; i < 8; i++) {
            float st = i * 0.1f, q = (p - st) / 0.42f;
            if (q <= 0 || q >= 1) continue;
            boolean left = i % 2 == 0;
            float x = (left ? 240 : 800) + (left ? -1 : 1) * q * 90 + (float) Math.sin(q * 8 + i) * 25;
            float y = 360 - q * 320;
            fxText.setTextSize(70 + r(i, 3) * 30);
            fxText.setColor(cols[i % 4]);
            fxText.setAlpha((int) (255 * Math.min(1, Math.min(q * 5, (1 - q) * 3))));
            c.save();
            c.rotate((float) Math.sin(q * 6 + i) * 15, x, y);
            c.drawText(n[i % 4], x, y, fxText);
            c.restore();
        }
    }

    private void drawSpinSparkles(Canvas c, float p) {
        int a = (int) (255 * Math.sin(p * Math.PI));
        for (int i = 0; i < 10; i++) {
            double ang = p * Math.PI * 3 + i * Math.PI / 5;
            float x = 510 + (float) Math.cos(ang) * 470;
            float y = 560 + (float) Math.sin(ang) * 300;
            drawShape(c, star, x, y, 18 + (i % 3) * 8, (float) (ang * 57), i % 2 == 0 ? 0xFFFFD45A : 0xFFFFFFFF, a);
        }
    }

    private void drawBubbles(Canvas c, float p, float t) {
        for (int i = 0; i < 10; i++) {
            float st = i * 0.075f, q = (p - st) / 0.5f;
            if (q <= 0 || q >= 1) continue;
            float dir = r(i, 4) - 0.5f;
            float x = MOUTH_CX + dir * 500 * ease(q) + (float) Math.sin(q * 7 + i) * 25;
            float y = MOUTH_CY - 20 - q * 470;
            float rad = 14 + 34 * ease(q * 1.5f) + r(i, 5) * 10;
            float a = Math.min(1, Math.min(q * 6, (1 - q) * 4));
            if (q > 0.9f) rad *= 1 + (q - 0.9f) * 4; // pukk
            fx.setColor(0xFFBDF4FF); fx.setAlpha((int) (40 * a));
            c.drawCircle(x, y, rad, fx);
            fxStroke.setStrokeWidth(4); fxStroke.setColor(0xFFD9FBFF); fxStroke.setAlpha((int) (210 * a));
            c.drawCircle(x, y, rad, fxStroke);
            fx.setColor(0xFFFFFFFF); fx.setAlpha((int) (230 * a));
            c.drawCircle(x - rad * 0.38f, y - rad * 0.38f, rad * 0.18f, fx);
        }
    }

    private void drawStarBurst(Canvas c, float p) {
        for (int i = 0; i < 14; i++) {
            double ang = i * Math.PI * 2 / 14 + r(i, 6) * 0.3;
            float dist = 120 + 560 * ease(p / 0.7f) * (0.75f + r(i, 7) * 0.35f);
            float x = 515 + (float) Math.cos(ang) * dist;
            float y = 540 + (float) Math.sin(ang) * dist * 0.85f;
            int a = (int) (255 * Math.min(1, Math.min(p * 8, (1 - p) * 2.5f)));
            drawShape(c, star, x, y, 24 + r(i, 8) * 22, p * 360 + i * 30, i % 3 == 0 ? 0xFFFFFFFF : 0xFFFFD45A, a);
        }
    }

    private void drawSneeze(Canvas c, float p) {
        if (p < 0.45f) return;
        float q = (p - 0.45f) / 0.55f;
        int a = (int) (255 * clamp01((1 - q) * 1.6f));
        for (int i = 0; i < 8; i++) {   // kis felhőcske az orrnál
            double ang = -Math.PI / 2 + (i - 3.5) * 0.35;
            float d = 40 + 230 * ease(q * 1.3f) * (0.6f + r(i, 9) * 0.5f);
            float x = NOSE_X + (float) Math.cos(ang) * d;
            float y = NOSE_Y + 20 + (float) Math.sin(ang) * d * 0.7f;
            fx.setColor(0xFFFFF3FA); fx.setAlpha((int) (a * 0.8f));
            c.drawCircle(x, y, 26 + 30 * q + r(i, 10) * 14, fx);
        }
        for (int i = 0; i < 7; i++) {   // csillámok
            double ang = -Math.PI / 2 + (i - 3) * 0.45;
            float d = 60 + 380 * ease(q);
            drawShape(c, star, NOSE_X + (float) Math.cos(ang) * d, NOSE_Y + (float) Math.sin(ang) * d * 0.8f,
                    14 + (i % 3) * 7, q * 300, i % 2 == 0 ? 0xFFFFD45A : 0xFF7FE3D6, a);
        }
        fxText.setTextSize(110);
        fxText.setColor(0xFFFFE9A8);
        fxText.setAlpha((int) (a * Math.min(1, q * 6)));
        c.drawText("Hapci!", 840, 210 - 40 * q, fxText);
    }

    private void drawRainbow(Canvas c, float p) {
        int[] cols = {0xFFFF6B6B, 0xFFFFA94D, 0xFFFFE066, 0xFF8CE99A, 0xFF74C0FC, 0xFF9775FA, 0xFFE599F7};
        float sweep = 180 * ease(p / 0.35f);
        float a = Math.min(1, (1 - p) * 4);
        fxStroke.setStrokeWidth(24);
        for (int i = 0; i < cols.length; i++) {
            float rad = 560 - i * 24;
            oval.set(511 - rad, 700 - rad, 511 + rad, 700 + rad);
            fxStroke.setColor(cols[i]);
            fxStroke.setAlpha((int) (200 * a));
            c.drawArc(oval, 180, sweep, false, fxStroke);
        }
        // felhőcskék a két végén
        fx.setColor(0xFFFFFFFF);
        fx.setAlpha((int) (235 * a * clamp01(p / 0.15f)));
        for (int side = -1; side <= 1; side += 2) {
            float cx = 511 + side * 488;
            c.drawCircle(cx - 40, 712, 45, fx);
            c.drawCircle(cx + 30, 705, 55, fx);
            c.drawCircle(cx, 672, 50, fx);
        }
    }

    private void drawSnow(Canvas c, float p, float t, int w, int h) {
        float a = env(p, 0.08f, 0.15f);
        float d = getResources().getDisplayMetrics().density;
        fx.setColor(0xFFFFFFFF);
        for (int i = 0; i < 80; i++) {
            float spd = 0.8f + r(i, 11) * 0.9f;
            float y = ((r(i, 12) + p * 1.6f * spd) % 1.15f - 0.08f) * h;
            float x = (r(i, 13) + (float) Math.sin(t * (0.8 + r(i, 14)) + i) * 0.03f) * w;
            float rad = (1.6f + r(i, 15) * 3.4f) * d;
            fx.setAlpha((int) (230 * a * (0.5f + 0.5f * r(i, 16))));
            c.drawCircle(x, y, rad, fx);
        }
    }

    private void drawFlyShadow(Canvas c, float p, int w, float baseY, float drawH, float s) {
        float up = p < 0.25f ? ease(p / 0.25f) : p > 0.8f ? 1 - ease((p - 0.8f) / 0.17f) : 1;
        float sw = 330 * s * (1 - 0.45f * up);
        fx.setColor(0xFF120C2A);
        fx.setAlpha((int) (110 * (1 - 0.5f * up)));
        oval.set(w / 2f - sw, baseY - 20 * s, w / 2f + sw, baseY + 20 * s);
        c.drawOval(oval, fx);
        // csillámpor szálldos lefelé repülés közben
        for (int i = 0; i < 8; i++) {
            float q = (p * 3 + r(i, 17)) % 1f;
            float x = w / 2f + (r(i, 18) - 0.5f) * 500 * s;
            float y = baseY - up * 0.25f * drawH + q * up * 0.25f * drawH;
            drawShape(c, star, x, y, (6 + r(i, 19) * 6) * s * 2, q * 200, 0xFFFFD45A, (int) (220 * up * (1 - q)));
        }
    }

    /** Pillangó: berepül, körbeszállja a kis sárkányt, leül a szarvára, aztán elrepül. */
    private void drawButterflyPath(Canvas c, float p, float t) {
        float x, y, flapSpeed = 26;
        boolean facingLeft;
        if (p < 0.33f) {
            float q = ease(p / 0.33f);
            x = 1250 + (HORN_X - 1250) * q + (float) Math.sin(q * Math.PI * 2) * 200 * (1 - q);
            y = -120 + (HORN_Y - 10 - (-120)) * q + (float) Math.sin(q * Math.PI * 3) * 120 * (1 - q);
            facingLeft = true;
        } else if (p < 0.62f) {
            x = HORN_X; y = HORN_Y - 10; flapSpeed = 5; facingLeft = true;
        } else {
            float q = ease((p - 0.62f) / 0.38f);
            x = HORN_X + (-300 - HORN_X) * q + (float) Math.sin(q * Math.PI * 2) * 160;
            y = HORN_Y - 10 + (-250 - HORN_Y) * q + (float) Math.sin(q * Math.PI * 4) * 70;
            facingLeft = true;
        }
        drawButterfly(c, x, y, t, flapSpeed, facingLeft);
    }

    private void drawButterfly(Canvas c, float x, float y, float t, float speed, boolean left) {
        float f = 0.25f + 0.75f * Math.abs((float) Math.cos(t * speed)); // szárnycsapás
        c.save();
        c.translate(x, y);
        if (!left) c.scale(-1, 1);
        c.rotate(-15);
        for (int side = -1; side <= 1; side += 2) {
            c.save();
            c.scale(side * f, 1);
            fx.setColor(0xFFC77DFF); fx.setAlpha(240);
            oval.set(0, -62, 62, 4); c.drawOval(oval, fx);           // felső szárny
            fx.setColor(0xFFFF8FD8);
            oval.set(2, -2, 44, 42); c.drawOval(oval, fx);            // alsó szárny
            fx.setColor(0xFFFFE6FA); fx.setAlpha(220);
            c.drawCircle(36, -30, 10, fx);                            // pötty
            c.restore();
        }
        fx.setColor(0xFF3A2450); fx.setAlpha(255);
        oval.set(-6, -40, 6, 30); c.drawOval(oval, fx);               // test
        fxStroke.setStrokeWidth(3); fxStroke.setColor(0xFF3A2450); fxStroke.setAlpha(255);
        c.drawLine(0, -38, -14, -62, fxStroke);                       // csápok
        c.drawLine(0, -38, 14, -62, fxStroke);
        c.restore();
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
        int w = getWidth(), h = getHeight();
        float s = scale(w, h);
        float dw = CW * s, dh = CH * s;
        float left = (w - dw) / 2f, top = (h - dh) / 2f;
        return x > left && x < left + dw && y > top && y < top + dh;
    }
}
