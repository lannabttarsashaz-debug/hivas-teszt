package hu.lanna.muse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * Almák a kocka alatt (🍎 emoji, hogy szépek legyenek). Módok:
 * AUTO   – egyenként előugranak, és maguktól kapnak számot;
 * TAP    – Anna egyenként megböki őket, mindegyik kap egy számot;
 * FEED   – Anna megböki, és az alma eltűnik (a kis sárkány megeszi);
 * QUIET  – csak ott vannak, szám nélkül.
 * Lehet két csoport is (összeadás, párbaj), és bal oldalon nagy számjegy.
 */
public class AlmaTabla extends View {

    private static final int MAX = 18; // két oldal 9–9 almája is kifér

    public static final int AUTO = 0, TAP = 1, FEED = 2, QUIET = 3;

    public interface Listener {
        void onCount(int k);       // egy alma kapott számot (k = a száma)
        void onAllCounted(int n);  // mind megvan
        void onFeed(int k);        // FEED: megevett egy almát (k = hányadikat)
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;

    private int n, mode, groupA, groupB;
    private boolean groups;
    private String mid = "+";
    private int[] badge = new int[MAX];     // a kiírt szám az alma alatt (0 = nincs)
    private long[] badgeAt = new long[MAX];
    private long[] goneAt = new long[MAX];  // FEED: mikor ette meg (0 = még megvan)
    private int counted, fed;
    private int gen;
    private long shownAt;
    private int digit = -1;
    private long digitAt;
    private final float[] ax = new float[MAX], ay = new float[MAX];
    private float ar;

    public AlmaTabla(Context c) {
        super(c);
        txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        txt.setTextAlign(Paint.Align.CENTER);
        emo.setTextAlign(Paint.Align.CENTER);
    }

    public void setListener(Listener l) { listener = l; }

    public void clear() { gen++; n = 0; digit = -1; groups = false; invalidate(); }

    private void reset(int count, int m) {
        gen++;
        n = Math.max(0, Math.min(MAX, count));
        mode = m;
        badge = new int[MAX]; badgeAt = new long[MAX]; goneAt = new long[MAX];
        counted = 0; fed = 0; digit = -1;
        shownAt = SystemClock.uptimeMillis();
    }

    public void setApples(int count, int m) {
        reset(count, m);
        groups = false;
        if (m == AUTO) autoBadges(null, 350);
        invalidate();
    }

    /** Két csoport: a + b alma. tap = Anna számolja meg mindet. */
    public void setGroups(int a, int b, String midLabel, boolean tap) {
        reset(a + b, tap ? TAP : QUIET);
        groups = true; groupA = a; groupB = n - a; mid = midLabel;
        invalidate();
    }

    /** A kis sárkány „számol”: a megadott számokat írja ki egymás után (lehet benne hiba is). */
    public void dragonCounts(int[] labels) {
        mode = QUIET;
        autoBadges(labels, 300);
    }

    private void autoBadges(int[] labels, long delay) {
        final int g = gen;
        for (int i = 0; i < n; i++) {
            final int idx = i;
            final int val = labels != null && i < labels.length ? labels[i] : i + 1;
            postDelayed(() -> {
                if (g != gen || idx >= n) return;
                badge[idx] = val; badgeAt[idx] = SystemClock.uptimeMillis();
                counted = idx + 1;
                if (listener != null) listener.onCount(val);
                if (idx == n - 1 && listener != null) listener.onAllCounted(n);
                invalidate();
            }, delay + i * 560L);
        }
    }

    /** Segítség: mindent újraszámol helyesen, lassan. */
    public void recountCorrectly() {
        gen++;
        mode = QUIET; // közben a bökés ne zavarjon bele a számozásba
        badge = new int[MAX];
        counted = 0;
        autoBadges(null, 250);
        invalidate();
    }

    public void showDigit(int d) { digit = d; digitAt = SystemClock.uptimeMillis(); invalidate(); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        if (mode != TAP && mode != FEED) return true;
        for (int i = 0; i < n; i++) {
            float dx = e.getX() - ax[i], dy = e.getY() - ay[i];
            if (dx * dx + dy * dy > ar * ar * 1.8f) continue;
            if (mode == TAP) {
                if (badge[i] != 0) return true;
                counted++;
                badge[i] = counted; badgeAt[i] = SystemClock.uptimeMillis();
                if (listener != null) listener.onCount(counted);
                if (counted == n && listener != null) listener.onAllCounted(n);
            } else {
                if (goneAt[i] != 0) return true;
                goneAt[i] = SystemClock.uptimeMillis();
                fed++;
                if (listener != null) listener.onFeed(fed);
            }
            invalidate();
            return true;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long now = SystemClock.uptimeMillis();
        boolean anim = false;
        float left = 0;
        if (digit >= 0) {
            left = w * 0.24f;
            float q = Math.min(1, (now - digitAt) / 380f);
            float sc = q < 1 ? (float) (1 + 0.25 * Math.sin(q * Math.PI)) * q : 1;
            if (q < 1) anim = true;
            p.setShader(new RadialGradient(left / 2, h / 2f, left * 0.7f, 0x77FFE27A, 0x00FFE27A, Shader.TileMode.CLAMP));
            c.drawCircle(left / 2, h / 2f, left * 0.7f, p);
            p.setShader(null);
            txt.setTextSize(h * 0.78f * sc);
            txt.setColor(0xFF1C7D74);
            txt.setShadowLayer(6, 0, 4, 0x55000000);
            c.drawText(String.valueOf(digit), left / 2, h / 2f + h * 0.27f * sc, txt);
            txt.clearShadowLayer();
        }
        if (n == 0) { if (anim) postInvalidateOnAnimation(); return; }

        float aw = w - left;
        if (groups) {
            float gap = aw * 0.12f;
            float gw = (aw - gap) / 2f;
            int rowsMax = Math.max(1, Math.max((groupA + 2) / 3, (groupB + 2) / 3));
            float ch = h * 0.92f / Math.max(rowsMax, 2);
            ar = Math.min(gw / 3f, ch) * 0.36f;
            layoutGroup(0, groupA, left, gw, h, rowsMax, ch);
            layoutGroup(groupA, groupB, left + gw + gap, gw, h, rowsMax, ch);
            txt.setTextSize(h * 0.3f);
            txt.setColor(0xFF1C7D74);
            c.drawText(mid, left + gw + gap / 2, h * 0.52f, txt);
        } else {
            int perRow = n <= 6 ? n : (n + 1) / 2;
            int rows = n <= 6 ? 1 : 2;
            float cw = aw / Math.max(perRow, 3), ch = h / (float) rows;
            ar = Math.min(cw, ch * 0.78f) * 0.36f;
            float startX = left + (aw - cw * perRow) / 2f;
            for (int i = 0; i < n; i++) {
                int row = i / perRow, col = i % perRow;
                int inRow = row == 0 ? Math.min(perRow, n) : n - perRow;
                float off = row == 1 ? (perRow - inRow) * cw / 2f : 0;
                ax[i] = startX + off + cw * (col + 0.5f);
                ay[i] = ch * (row + 0.4f);
            }
        }
        emo.setTextSize(ar * 2.1f);
        for (int i = 0; i < n; i++) {
            long since = now - shownAt - i * 70L;
            float q = since <= 0 ? 0 : Math.min(1, since / 320f);
            if (q < 1) anim = true;
            float sc = q <= 0 ? 0 : (float) (q + 0.28 * Math.sin(q * Math.PI));
            c.save();
            if (goneAt[i] != 0) { // megette: felszáll és eltűnik
                float g = Math.min(1, (now - goneAt[i]) / 450f);
                if (g >= 1) { c.restore(); continue; }
                anim = true;
                sc *= 1 - g;
                c.translate(0, -g * ar * 3);
            }
            if (sc > 0) {
                p.setColor(0x22000000);
                c.drawOval(ax[i] - ar * 0.7f * sc, ay[i] + ar * 0.85f, ax[i] + ar * 0.7f * sc, ay[i] + ar * 1.05f, p);
                c.save();
                c.scale(sc, sc, ax[i], ay[i]);
                c.drawText("🍎", ax[i], ay[i] + ar * 0.72f, emo);
                c.restore();
            }
            c.restore();
            if (badge[i] != 0 && goneAt[i] == 0) {
                float bq = Math.min(1, (now - badgeAt[i]) / 220f);
                if (bq < 1) anim = true;
                float by = ay[i] + ar * 1.5f, br = ar * 0.45f * (0.6f + 0.4f * bq);
                p.setColor(0xFFFFF8E6);
                c.drawCircle(ax[i], by, br, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(ar * 0.07f);
                p.setColor(0xFF5BC8B8);
                c.drawCircle(ax[i], by, br, p);
                p.setStyle(Paint.Style.FILL);
                txt.setTextSize(ar * 0.6f);
                txt.setColor(0xFF1C5F59);
                c.drawText(String.valueOf(badge[i]), ax[i], by + ar * 0.21f, txt);
            }
        }
        if (anim) postInvalidateOnAnimation();
    }

    private void layoutGroup(int from, int cnt, float x0, float gw, int h, int rows, float ch) {
        float cw = gw / 3f;
        for (int i = 0; i < cnt; i++) {
            int row = i / 3, col = i % 3;
            int inRow = Math.min(3, cnt - row * 3);
            float off = (3 - inRow) * cw / 2f;
            ax[from + i] = x0 + off + cw * (col + 0.5f);
            ay[from + i] = h * (rows > 2 ? 0.5f : 0.4f) + (row - (rows - 1) / 2f) * ch;
        }
    }
}
