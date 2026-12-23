package hu.lanna.muse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/** Homokóra: a felső homok az idő fogyásával átpereg az alsóba, alatta a hátralévő percek száma. */
public class HomokoraView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path glass = new Path();
    private float left = 1f; // 1 = tele, 0 = letelt
    private String label = "";
    private boolean running;

    public HomokoraView(Context c) {
        super(c);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    public void set(float fraction, String text, boolean run) {
        left = Math.max(0, Math.min(1, fraction));
        label = text;
        running = run;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), th = h * 0.24f;
        float gh = h - th, cx = w / 2, half = Math.min(w * 0.34f, gh * 0.34f);
        float top = gh * 0.08f, bot = gh * 0.92f, mid = (top + bot) / 2, neck = half * 0.1f;
        float t = SystemClock.uptimeMillis() / 1000f;
        boolean low = left <= 0.25f;
        c.save();
        if (running && left <= 0) c.rotate((float) Math.sin(t * 6) * 4, cx, mid); // letelt: billeg

        glass.reset();
        glass.moveTo(cx - half, top); glass.lineTo(cx + half, top);
        glass.cubicTo(cx + half, mid - half * 0.5f, cx + neck, mid - half * 0.3f, cx + neck, mid);
        glass.cubicTo(cx + neck, mid + half * 0.3f, cx + half, mid + half * 0.5f, cx + half, bot);
        glass.lineTo(cx - half, bot);
        glass.cubicTo(cx - half, mid + half * 0.5f, cx - neck, mid + half * 0.3f, cx - neck, mid);
        glass.cubicTo(cx - neck, mid - half * 0.3f, cx - half, mid - half * 0.5f, cx - half, top);
        glass.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x44FFFFFF);
        c.drawPath(glass, p);

        c.save();
        c.clipPath(glass);
        p.setColor(low ? 0xFFFF8A5C : 0xFFFFD45A);
        float hh = mid - top;
        // a kúpos üveg miatt gyök szerint fogy, így egyenletesnek látszik
        c.drawRect(0, mid - hh * 0.9f * (float) Math.sqrt(left), w, mid, p);
        float fill = 1 - (float) Math.sqrt(left);
        c.drawRect(0, bot - hh * 0.9f * fill, w, bot, p);
        if (running && left > 0) c.drawRect(cx - neck * 0.35f, mid, cx + neck * 0.35f, bot, p);
        c.restore();

        p.setColor(0xFFD8A53A);
        c.drawRoundRect(cx - half * 1.2f, top - gh * 0.05f, cx + half * 1.2f, top + gh * 0.02f, 8, 8, p);
        c.drawRoundRect(cx - half * 1.2f, bot - gh * 0.02f, cx + half * 1.2f, bot + gh * 0.05f, 8, 8, p);
        c.restore();

        p.setColor(low ? 0xFFFFB08F : 0xFFFFF4D6);
        p.setTextSize(th * 0.86f);
        c.drawText(label, cx, h - th * 0.12f, p);
        if (running && left <= 0) postInvalidateDelayed(40);
    }
}
