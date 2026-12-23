package hu.lanna.muse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * Almák a kocka alatt. Módok:
 * AUTO   – egyenként előugranak, és maguktól kapnak számot (szabad dobás);
 * TAP    – Anna egyenként megböki őket, és mindegyik kap egy számot (számolás);
 * GIVE   – Anna kiválogat annyit, amennyit a kis sárkány kér (mennyiségek);
 * GROUPS – két csoport egymás mellett (összeadás, összehasonlítás), számok nélkül.
 * Bal oldalon megjelenhet a nagy számjegy is.
 */
public class AlmaTabla extends View {

    public static final int AUTO = 0, TAP = 1, GIVE = 2, GROUPS = 3;

    public interface Listener {
        void onCount(int k);       // egy almát megszámoltak (k = hányadik)
        void onAllCounted(int n);  // mind megvan
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path leaf = new Path();
    private Listener listener;

    private int n, mode, groupA, groupB;
    private int[] order = new int[12];  // order[i] = hányadikként számolták meg (0 = még nem)
    private int counted;
    private int gen; // minden új feladványnál nő: a régi, késleltetett számolások ne keveredjenek bele
    private long shownAt;
    private int digit = -1;
    private long digitAt;
    private String[] groupLabels;
    private final float[] ax = new float[12], ay = new float[12];
    private float ar;

    public AlmaTabla(Context c) {
        super(c);
        txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        txt.setTextAlign(Paint.Align.CENTER);
        leaf.moveTo(0, 0);
        leaf.cubicTo(0.35f, -0.35f, 0.85f, -0.3f, 1f, 0f);
        leaf.cubicTo(0.7f, 0.25f, 0.3f, 0.25f, 0, 0);
        leaf.close();
    }

    public void setListener(Listener l) { listener = l; }

    public void clear() { gen++; n = 0; digit = -1; groupLabels = null; invalidate(); }

    public void setApples(int count, int m) {
        n = Math.max(0, Math.min(12, count));
        mode = m;
        order = new int[12];
        counted = 0;
        digit = -1;
        groupLabels = null;
        shownAt = SystemClock.uptimeMillis();
        final int g = ++gen;
        if (m == AUTO) {
            // maguktól számolódnak, egyenként
            for (int i = 0; i < n; i++) {
                final int k = i + 1;
                postDelayed(() -> {
                    if (g != gen || mode != AUTO || k > n) return;
                    order[k - 1] = k; counted = k;
                    if (listener != null) listener.onCount(k);
                    if (k == n && listener != null) listener.onAllCounted(n);
                    invalidate();
                }, 350L + i * 520L);
            }
        }
        invalidate();
    }

    /** Két csoport: a + b alma (összeadás, összehasonlítás). */
    public void setGroups(int a, int b, String[] labels) {
        gen++;
        n = Math.min(12, a + b); groupA = a; groupB = n - a; mode = GROUPS;
        order = new int[12]; counted = 0; digit = -1;
        groupLabels = labels;
        shownAt = SystemClock.uptimeMillis();
        invalidate();
    }

    public void showDigit(int d) { digit = d; digitAt = SystemClock.uptimeMillis(); invalidate(); }

    public int getGiven() { return counted; }

    /** Minden alma megszámolva (pl. hibás válasz után közösen megszámoljuk). */
    public void countAllSlowly() {
        final int g = gen;
        int start = counted;
        int step = 0;
        for (int i = 0; i < n; i++) {
            if (order[i] != 0) continue;
            final int idx = i;
            postDelayed(() -> {
                if (g != gen || order[idx] != 0) return;
                counted++;
                order[idx] = counted;
                if (listener != null) listener.onCount(counted);
                if (counted == n && listener != null) listener.onAllCounted(n);
                invalidate();
            }, 300L + (step++) * 600L);
        }
        if (start == n && listener != null) listener.onAllCounted(n);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        if (mode != TAP && mode != GIVE) return true;
        for (int i = 0; i < n; i++) {
            float dx = e.getX() - ax[i], dy = e.getY() - ay[i];
            if (dx * dx + dy * dy > ar * ar * 1.6f) continue;
            if (mode == TAP) {
                if (order[i] != 0) return true;
                counted++;
                order[i] = counted;
                if (listener != null) listener.onCount(counted);
                if (counted == n && listener != null) listener.onAllCounted(n);
            } else { // GIVE: ki-be válogatás, a számozás mindig sorban marad
                if (order[i] != 0) {
                    int was = order[i];
                    order[i] = 0;
                    for (int j = 0; j < n; j++) if (order[j] > was) order[j]--;
                    counted--;
                } else {
                    counted++;
                    order[i] = counted;
                    if (listener != null) listener.onCount(counted);
                }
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
            left = w * 0.26f;
            float q = Math.min(1, (now - digitAt) / 380f);
            float sc = q < 1 ? (float) (1 + 0.25 * Math.sin(q * Math.PI)) * q : 1;
            if (q < 1) anim = true;
            // ragyogás
            p.setShader(new RadialGradient(left / 2, h / 2f, left * 0.7f, 0x66FFE27A, 0x00FFE27A, Shader.TileMode.CLAMP));
            c.drawCircle(left / 2, h / 2f, left * 0.7f, p);
            p.setShader(null);
            txt.setTextSize(h * 0.8f * sc);
            txt.setColor(0xFF1C7D74);
            txt.setShadowLayer(6, 0, 4, 0x55000000);
            c.drawText(String.valueOf(digit), left / 2, h / 2f + h * 0.28f * sc, txt);
            txt.clearShadowLayer();
        }
        if (n == 0) { if (anim) postInvalidateOnAnimation(); return; }

        float aw = w - left;
        if (mode == GROUPS) {
            float gap = aw * 0.12f;
            float gw = (aw - gap) / 2f;
            int rowsMax = Math.max(1, Math.max((groupA + 2) / 3, (groupB + 2) / 3));
            float gch = h * 0.86f / Math.max(rowsMax, 2);
            ar = Math.min(gw / 3f, gch) * 0.4f;
            layoutGroup(0, groupA, left, gw, h, rowsMax, gch);
            layoutGroup(groupA, groupB, left + gw + gap, gw, h, rowsMax, gch);
            txt.setTextSize(h * 0.32f);
            txt.setColor(0xFF1C7D74);
            String mid = groupLabels != null && groupLabels.length > 2 ? groupLabels[2] : "+";
            c.drawText(mid, left + gw + gap / 2, h * 0.52f, txt);
            if (groupLabels != null) {
                txt.setTextSize(h * 0.11f);
                c.drawText(groupLabels[0], left + gw / 2, h * 0.98f, txt);
                c.drawText(groupLabels[1], left + gw * 1.5f + gap, h * 0.98f, txt);
            }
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
                ay[i] = ch * (row + 0.42f);
            }
        }
        for (int i = 0; i < n; i++) {
            long since = now - shownAt - (mode == AUTO ? i * 520L : i * 60L);
            float q = since <= 0 ? 0 : Math.min(1, since / 320f);
            if (q < 1) anim = true;
            float sc = q <= 0 ? 0 : (float) (q + 0.28 * Math.sin(q * Math.PI));
            if (sc <= 0) continue;
            boolean sel = order[i] != 0;
            if (mode == GIVE && sel) { // kiválasztott: aranykarika
                p.setColor(0x88FFD45A);
                c.drawCircle(ax[i], ay[i], ar * 1.35f * sc, p);
            }
            drawApple(c, ax[i], ay[i], ar * sc, mode == TAP && !sel ? 0.92f : 1f);
            if (sel && mode != GROUPS) {
                float by = ay[i] + ar * 1.45f;
                p.setColor(0xFFFFF8E6);
                c.drawCircle(ax[i], by, ar * 0.42f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(ar * 0.06f);
                p.setColor(0xFFE2D3B0);
                c.drawCircle(ax[i], by, ar * 0.42f, p);
                p.setStyle(Paint.Style.FILL);
                txt.setTextSize(ar * 0.55f);
                txt.setColor(0xFF1C5F59);
                c.drawText(String.valueOf(order[i]), ax[i], by + ar * 0.2f, txt);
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
            ay[from + i] = h * 0.43f + (row - (rows - 1) / 2f) * ch;
        }
    }

    private void drawApple(Canvas c, float x, float y, float r, float dim) {
        // árnyék
        p.setColor(0x26000000);
        c.drawOval(x - r * 0.8f, y + r * 0.85f, x + r * 0.8f, y + r * 1.1f, p);
        // test
        p.setShader(new RadialGradient(x - r * 0.35f, y - r * 0.3f, r * 1.4f,
                dim < 1 ? 0xFFF07A70 : 0xFFFF6B5E, dim < 1 ? 0xFFB8322C : 0xFFC81E1E, Shader.TileMode.CLAMP));
        c.drawCircle(x - r * 0.36f, y + r * 0.08f, r * 0.72f, p);
        c.drawCircle(x + r * 0.36f, y + r * 0.08f, r * 0.72f, p);
        c.drawCircle(x, y + r * 0.2f, r * 0.7f, p);
        p.setShader(null);
        // csillanás
        p.setColor(0x88FFFFFF);
        c.drawOval(x - r * 0.65f, y - r * 0.45f, x - r * 0.3f, y + r * 0.05f, p);
        // szár
        p.setColor(0xFF6B3E1E);
        c.drawRoundRect(x - r * 0.06f, y - r * 0.85f, x + r * 0.07f, y - r * 0.45f, r * 0.05f, r * 0.05f, p);
        // levél
        c.save();
        c.translate(x + r * 0.05f, y - r * 0.68f);
        c.rotate(-20);
        c.scale(r * 0.62f, r * 0.62f);
        p.setColor(0xFF58B04A);
        c.drawPath(leaf, p);
        c.restore();
    }
}
