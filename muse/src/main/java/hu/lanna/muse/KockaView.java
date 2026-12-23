package hu.lanna.muse;

import android.content.Context;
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
 * Egy vagy két térhatású dobókocka. Dobáskor pattognak, forognak, a lapjuk villog, aztán megállnak.
 * Kockaszín (skin) és pöttyfajta (pötty, számjegy, szívecske, alma) választható.
 */
public class KockaView extends View {

    public interface Done { void onDone(int[] values); }

    // kockaszínek: lap felső, lap alsó, oldal, pötty, keret
    static final String[] SKIN_NAMES = {"Klasszikus", "Szivárvány", "Arany", "Kristály", "Csillag"};
    static final int[] SKIN_NEED = {0, 5, 15, 30, 50}; // ennyi megszerzett alma kell hozzá
    private static final int[][] SKINS = {
            {0xFFFFFDF6, 0xFFF1E9D6, 0xFFD9CDB3, 0xFF1F8079, 0xFFE7DCC2},
            {0xFFFFF0F7, 0xFFE8F4FF, 0xFFC8B6E8, 0xFFE0457B, 0xFFFFC2DA},
            {0xFFFFE9A0, 0xFFF1C24E, 0xFFC99520, 0xFF8A4B08, 0xFFFFF1C4},
            {0xFFE8FBFF, 0xFFB8E8F5, 0xFF86C3D8, 0xFF2D6FA8, 0xFFFFFFFF},
            {0xFF4A3B8C, 0xFF2B2160, 0xFF1A1440, 0xFFFFE27A, 0xFF8E7BE0},
    };
    static final String[] PIP_NAMES = {"Pöttyös", "Számos", "Szíves", "Almás"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path heart = new Path(), apple = new Path(), side = new Path();
    private final Random rnd = new Random();

    private int count = 1;
    private int[] values = {3, 5};
    private final int[] shown = {3, 5};
    private int skin, pip;
    private long rollStart = -1, rollDur = 1100, lastFlip;
    private Done done;
    private String[] labels;
    private int highlight = -1; // kiemelt kocka (pl. aki nyert)
    private boolean inviting;     // bökd meg! – a kocka hívogatóan ugrál, mellette egy kis kéz
    private final long born = SystemClock.uptimeMillis();
    private float singleX = 0.5f; // egy kockánál hol álljon (a szélesség arányában)
    private boolean wide;         // két kockánál messzebb egymástól (a sárkány két oldalán)
    private final RectF[] hit = {new RectF(), new RectF()};

    public KockaView(Context c) {
        super(c);
        txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        txt.setTextAlign(Paint.Align.CENTER);
        heart.moveTo(0, 0.38f);
        heart.cubicTo(-0.62f, -0.02f, -0.5f, -0.6f, 0f, -0.25f);
        heart.cubicTo(0.5f, -0.6f, 0.62f, -0.02f, 0f, 0.38f);
        heart.close();
        apple.addCircle(-0.2f, 0.05f, 0.38f, Path.Direction.CW);
        apple.addCircle(0.2f, 0.05f, 0.38f, Path.Direction.CW);
    }

    public void setCount(int n) { count = Math.max(1, Math.min(2, n)); invalidate(); }
    public int getCount() { return count; }
    public void setSkin(int s) { skin = s; invalidate(); }
    public void setPip(int s) { pip = s; invalidate(); }
    public void setLabels(String[] l) { labels = l; invalidate(); }
    public void setHighlight(int i) { highlight = i; invalidate(); }
    public boolean isRolling() { return rollStart > 0; }
    public void setInviting(boolean on) { inviting = on; invalidate(); }
    private float cyFrac = 0.55f, sizeFrac = -1;
    /** Függőleges hely (0..1) és méret a szélesség arányában (-1 = magától). */
    public void setPlacement(float single, boolean wideTwo, float cy, float size) {
        singleX = single; wide = wideTwo; cyFrac = cy; sizeFrac = size; invalidate();
    }

    /** Csak magára a kockára koppintás számít, máshol átengedi az érintést (pl. a sárkánynak). */
    @Override
    public boolean onTouchEvent(android.view.MotionEvent e) {
        if (!hasOnClickListeners()) return false;
        boolean on = false;
        for (int i = 0; i < count; i++) if (hit[i].contains(e.getX(), e.getY())) on = true;
        if (!on) return false;
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) performClick();
        return true;
    }

    @Override
    public boolean performClick() { return super.performClick(); }

    /** Megmutat adott értékeket dobás nélkül. */
    public void show(int... v) {
        for (int i = 0; i < v.length && i < 2; i++) { values[i] = v[i]; shown[i] = v[i]; }
        invalidate();
    }

    /** Dobás előre megadott eredménnyel (null = véletlen). */
    public void roll(Done d, int[] forced) {
        if (rollStart > 0) return;
        values = new int[]{1 + rnd.nextInt(6), 1 + rnd.nextInt(6)};
        if (forced != null) for (int i = 0; i < forced.length && i < 2; i++) values[i] = forced[i];
        done = d;
        highlight = -1;
        inviting = false;
        rollStart = SystemClock.uptimeMillis();
        rollDur = 1000 + rnd.nextInt(300);
        invalidate();
    }

    /** Félbehagyja a dobást (játékváltáskor), az eredményt már nem jelenti. */
    public void cancelRoll() {
        rollStart = -1;
        done = null;
        lastFlip = 0;
        shown[0] = values[0]; shown[1] = values[1];
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        int w = getWidth(), h = getHeight();
        float prog = 1;
        if (rollStart > 0) {
            prog = (now - rollStart) / (float) rollDur;
            if (now - lastFlip > 70 + 160 * prog * prog) {
                lastFlip = now;
                for (int i = 0; i < 2; i++) shown[i] = 1 + rnd.nextInt(6);
            }
            if (prog >= 1) {
                prog = 1;
                rollStart = -1;
                lastFlip = now;
                shown[0] = values[0]; shown[1] = values[1];
                Done d = done; done = null;
                if (d != null) post(() -> d.onDone(new int[]{values[0], values[1]}));
            }
        }
        float labelH = labels != null ? h * 0.16f : 0;
        float size = Math.min(count == 1 ? Math.min(w * 0.8f, w * (1 - Math.abs(singleX - 0.5f) * 2) * 0.8f + 1)
                : w * (wide ? 0.3f : 0.42f), (h - labelH) * 0.72f);
        if (count == 1 && singleX != 0.5f) size = Math.min(w * 0.4f, (h - labelH) * 0.72f);
        if (sizeFrac > 0) size = Math.min(w * sizeFrac, (h - labelH) * 0.4f);
        for (int i = 0; i < count; i++) {
            float cx = count == 1 ? w * singleX : w * (i == 0 ? (wide ? 0.18f : 0.27f) : (wide ? 0.82f : 0.73f));
            float cy = (h - labelH) * cyFrac;
            float rot = 0, bounce = 0, sq = 0;
            if (prog < 1) {
                float q = prog + i * 0.07f;
                bounce = -Math.abs((float) Math.sin(q * Math.PI * 3.2f)) * size * 0.35f * (1 - prog);
                rot = (float) Math.sin(q * 11 + i) * 35 * (1 - prog);
            } else if (rollStart < 0 && now - lastFlip < 260) {
                sq = (float) Math.sin((now - lastFlip) / 260f * Math.PI) * 0.06f; // leérkezés
            } else if (inviting) {
                float t = (now - born) / 1000f + i * 0.4f;
                bounce = -Math.abs((float) Math.sin(t * 3.2f)) * size * 0.07f;
            }
            drawDie(c, cx, cy + bounce, size, rot, sq, shown[i], i == highlight);
            hit[i].set(cx - size * 0.6f, cy - size * 0.6f, cx + size * 0.6f, cy + size * 0.6f);
            if (inviting && i == (labels != null ? 0 : count - 1)) { // kis kéz mutatja, hogy ide kell bökni
                float t = (now - born) / 1000f;
                txt.setTextSize(size * 0.42f);
                c.drawText("👆", cx + size * 0.32f, cy + size * 0.78f + (float) Math.sin(t * 5) * size * 0.06f, txt);
            }
            if (labels != null && i < labels.length) {
                // a felirat (koronákkal együtt) mindig elfér a saját felén
                float ts = labelH * 0.62f, maxW = w * 0.46f;
                txt.setTextSize(ts);
                float tw = txt.measureText(labels[i]);
                if (tw > maxW) { txt.setTextSize(ts * maxW / tw); tw = maxW; }
                float lo = (count == 1 ? 0 : i * w / 2f) + tw / 2 + w * 0.02f;
                float hi = (count == 1 ? w : (i + 1) * w / 2f) - tw / 2 - w * 0.02f;
                txt.setColor(0xFF1F6F69);
                c.drawText(labels[i], Math.max(lo, Math.min(hi, cx)), h - labelH * 0.25f, txt);
            }
        }
        if (rollStart > 0 || now - lastFlip < 300 || inviting) postInvalidateOnAnimation();
    }

    private void drawDie(Canvas c, float cx, float cy, float s, float rot, float sq, int v, boolean hl) {
        int[] k = SKINS[skin];
        c.save();
        c.translate(cx, cy);
        c.rotate(rot);
        c.scale(1 + sq, 1 - sq);
        float half = s / 2f, rad = s * 0.2f, d = s * 0.11f; // d = a kocka "mélysége"

        // árnyék
        p.setShader(null);
        p.setColor(0x33000000);
        rf.set(-half * 0.9f, half + d * 0.4f, half * 1.15f, half + d * 1.4f);
        c.drawOval(rf, p);

        if (hl) { // ragyogás a nyertes körül
            p.setColor(0x66FFE27A);
            rf.set(-half - d * 1.5f, -half - d * 1.5f, half + d * 2.5f, half + d * 2.5f);
            c.drawRoundRect(rf, rad * 1.6f, rad * 1.6f, p);
        }
        // oldallap (jobb-alsó vastagság)
        p.setColor(k[2]);
        rf.set(-half + d, -half + d, half + d, half + d);
        c.drawRoundRect(rf, rad, rad, p);
        // előlap színátmenettel
        p.setShader(new LinearGradient(-half, -half, half, half, k[0], k[1], Shader.TileMode.CLAMP));
        rf.set(-half, -half, half, half);
        c.drawRoundRect(rf, rad, rad, p);
        p.setShader(null);
        // csillanás
        p.setColor(0x55FFFFFF);
        rf.set(-half * 0.82f, -half * 0.86f, half * 0.3f, -half * 0.55f);
        c.drawRoundRect(rf, rad * 0.6f, rad * 0.6f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.02f);
        p.setColor(k[4]);
        rf.set(-half, -half, half, half);
        c.drawRoundRect(rf, rad, rad, p);
        p.setStyle(Paint.Style.FILL);

        if (skin == 4) { // csillagkocka: apró csillagok a lapon
            p.setColor(0x66FFFFFF);
            for (int i = 0; i < 7; i++) c.drawCircle(-half * 0.8f + (i * 37 % 100) / 100f * s * 0.8f, -half * 0.7f + (i * 61 % 100) / 100f * s * 0.8f, s * 0.012f, p);
        }

        if (pip == 1) { // számjegy
            txt.setColor(k[3]);
            txt.setTextSize(s * 0.62f);
            c.drawText(String.valueOf(v), 0, s * 0.22f, txt);
        } else {
            float o = s * 0.27f, pr = s * 0.095f;
            float[][] pos = pips(v, o);
            for (float[] q : pos) {
                if (pip == 0) {
                    p.setColor(k[3]);
                    c.drawCircle(q[0], q[1], pr, p);
                } else if (pip == 2) {
                    drawPath(c, heart, q[0], q[1], pr * 2.3f, 0xFFE0457B);
                } else {
                    drawPath(c, apple, q[0], q[1], pr * 1.7f, 0xFFE2403A);
                    p.setColor(0xFF5BA84A);
                    c.drawOval(q[0], q[1] - pr * 1.25f, q[0] + pr * 0.8f, q[1] - pr * 0.75f, p);
                }
            }
        }
        c.restore();
    }

    private void drawPath(Canvas c, Path path, float x, float y, float size, int color) {
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        p.setColor(color);
        c.drawPath(path, p);
        c.restore();
    }

    private static float[][] pips(int v, float o) {
        switch (v) {
            case 1: return new float[][]{{0, 0}};
            case 2: return new float[][]{{-o, -o}, {o, o}};
            case 3: return new float[][]{{-o, -o}, {0, 0}, {o, o}};
            case 4: return new float[][]{{-o, -o}, {o, -o}, {-o, o}, {o, o}};
            case 5: return new float[][]{{-o, -o}, {o, -o}, {0, 0}, {-o, o}, {o, o}};
            default: return new float[][]{{-o, -o}, {o, -o}, {-o, 0}, {o, 0}, {-o, o}, {o, o}};
        }
    }
}
