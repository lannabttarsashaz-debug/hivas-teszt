package hu.lanna.muse;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Esti kaland – mese oldalak (anya felolvassa), tovább nyíl,
 * utána a kis sárkány együtt csinálja a feladatot Annával.
 * Nem Activity, hanem nézet: a lebegő ablakban és az appban is mehet.
 */
public class KalandNezet {

    private static final int STORY = 0, TASK = 1, END = 2;
    private static final long FOLYTATAS_MS = 3 * 60 * 60_000L; // ennyi ideig folytatja onnan, ahol abbamaradt

    private static final class Page {
        final int type; final String text; final int task;
        Page(int type, String text, int task) { this.type = type; this.text = text; this.task = task; }
    }

    private static final int T_FOG = 1, T_WC = 2, T_PELUS = 3, T_PIZSAMA = 4;

    private final Page[] pages = {
            new Page(STORY, Mese.INDULAS, 0),
            new Page(STORY, Mese.FOGMOSAS, 0),
            new Page(TASK, "Töltjük a sárkányautót!\nSikálás a kis sárkánnyal!", T_FOG),
            new Page(STORY, Mese.WC, 0),
            new Page(TASK, "Psszt! Elbújunk a titkos bázison…", T_WC),
            new Page(STORY, Mese.PELUS, 0),
            new Page(TASK, "Varázspelus fel! Szupererő!", T_PELUS),
            new Page(STORY, Mese.PIZSAMA, 0),
            new Page(TASK, "Elefántjelmez fel!\nTö-tööö!", T_PIZSAMA),
            new Page(STORY, Mese.VEGE, 0),
            new Page(END, null, 0),
    };

    private final Context ctx;
    private final Runnable onExit;
    private final FrameLayout root;
    private final android.content.SharedPreferences prefs;
    private int idx;
    private long lastStep;
    private MuseView muse;
    private FrameLayout museFrame;
    private ScrollView storyScroll;
    private TextView storyText, caption, prop, next, back, moon;
    private ObjectAnimator propAnim;
    private final Handler h = new Handler(Looper.getMainLooper());
    private float dp;

    // zene: nyugodt dallam a meséhez, vidám a feladatokhoz
    private android.media.MediaPlayer mpMese, mpFeladat, current;
    private float curVol, targetVol;
    private boolean muted;
    private TextView muteBtn;
    private final Runnable fader = new Runnable() {
        @Override public void run() {
            if (current == null) return;
            float step = 0.04f;
            if (Math.abs(curVol - targetVol) <= step) curVol = targetVol;
            else curVol += curVol < targetVol ? step : -step;
            float v = muted ? 0 : curVol;
            try { current.setVolume(v, v); } catch (Exception ignored) {}
            if (curVol != targetVol) h2.postDelayed(this, 60);
            else if (curVol == 0) { try { current.pause(); } catch (Exception ignored) {} }
        }
    };
    private final Handler h2 = new Handler(Looper.getMainLooper());

    public View getView() { return root; }

    public KalandNezet(Context c, Runnable exit) {
        ctx = c;
        onExit = exit;
        prefs = ctx.getSharedPreferences("muse", Context.MODE_PRIVATE);
        dp = ctx.getResources().getDisplayMetrics().density;

        root = new FrameLayout(ctx);
        root.setKeepScreenOn(true);
        root.setBackgroundColor(0xFF1B1038);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        museFrame = new FrameLayout(ctx);
        muse = new MuseView(ctx, true);
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        museFrame.addView(muse, new FrameLayout.LayoutParams(-1, -1));

        caption = new TextView(ctx);
        caption.setTextSize(26);
        caption.setTextColor(0xFFFFF4D6);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        caption.setGravity(Gravity.CENTER);
        caption.setShadowLayer(8, 0, 2, 0xFF000000);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        cl.topMargin = (int) (80 * dp); // a némítógomb alatt
        cl.leftMargin = cl.rightMargin = (int) (16 * dp);
        museFrame.addView(caption, cl);

        prop = new TextView(ctx);
        prop.setGravity(Gravity.CENTER);
        prop.setIncludeFontPadding(false);
        museFrame.addView(prop, new FrameLayout.LayoutParams(-2, -2));

        col.addView(museFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        storyScroll = new ScrollView(ctx);
        GradientDrawable card = new GradientDrawable();
        card.setColor(0xF02A1B4D);
        card.setCornerRadii(new float[]{28 * dp, 28 * dp, 28 * dp, 28 * dp, 0, 0, 0, 0});
        card.setStroke((int) (2 * dp), 0x66D8B76A);
        storyScroll.setBackground(card);
        storyText = new TextView(ctx);
        storyText.setTextSize(21);
        storyText.setLineSpacing(0, 1.25f);
        storyText.setTextColor(0xFFFFF4D6);
        storyText.setTypeface(Typeface.SERIF);
        int pad = (int) (22 * dp);
        storyText.setPadding(pad, pad, pad, (int) (110 * dp));
        storyScroll.addView(storyText);
        col.addView(storyScroll, new LinearLayout.LayoutParams(-1, 0, 1.7f));

        next = roundBtn("➜", 76, 0xFFD8A53A, 0xFFFFE9A8);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams((int) (76 * dp), (int) (76 * dp), Gravity.BOTTOM | Gravity.END);
        nl.rightMargin = nl.bottomMargin = (int) (24 * dp);
        root.addView(next, nl);
        next.setOnClickListener(v -> step(1));

        back = roundBtn("←", 52, 0x553D2A6B, 0x99D8B76A);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams((int) (52 * dp), (int) (52 * dp), Gravity.BOTTOM | Gravity.START);
        bl.leftMargin = bl.bottomMargin = (int) (30 * dp);
        root.addView(back, bl);
        back.setOnClickListener(v -> step(-1));

        moon = roundBtn("🌙", 84, 0xFF3D2A6B, 0xFFFFE9A8);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams((int) (84 * dp), (int) (84 * dp), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        ml.bottomMargin = (int) (24 * dp);
        root.addView(moon, ml);
        moon.setOnClickListener(v -> goodNight());

        muted = prefs.getBoolean("kalandNema", false);
        muteBtn = roundBtn(muted ? "🔇" : "🎵", 52, 0x553D2A6B, 0x99D8B76A);
        FrameLayout.LayoutParams ql = new FrameLayout.LayoutParams((int) (52 * dp), (int) (52 * dp), Gravity.TOP | Gravity.END);
        ql.rightMargin = ql.topMargin = (int) (20 * dp);
        root.addView(muteBtn, ql);
        muteBtn.setOnClickListener(v -> {
            muted = !muted;
            prefs.edit().putBoolean("kalandNema", muted).apply();
            muteBtn.setText(muted ? "🔇" : "🎵");
            if (current != null) {
                float vol = muted ? 0 : curVol;
                current.setVolume(vol, vol);
                if (!muted && targetVol > 0 && !current.isPlaying()) current.start();
            }
        });
        mpMese = player(R.raw.zene_mese);
        mpFeladat = player(R.raw.zene_feladat);

        // méretváltozáskor (telefon nyitása-csukása) a feladat kelléke a helyére kerül
        museFrame.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (pages[idx].type == TASK && or > ol && (r - l != or - ol || b - t != ob - ot)) {
                h.removeCallbacksAndMessages(null);
                h.postDelayed(() -> { stopProp(); startTask(pages[idx]); }, 150);
            }
        });

        boolean fresh = System.currentTimeMillis() - prefs.getLong("kalandIdo", 0) < FOLYTATAS_MS;
        go(fresh ? Math.max(0, Math.min(pages.length - 1, prefs.getInt("kalandOldal", 0))) : 0);
    }

    /** Lapozás; a véletlen dupla koppintás nem ugrik kettőt. Az első oldalról vissza = kilépés. */
    private void step(int d) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastStep < 500) return;
        lastStep = now;
        if (idx + d < 0) { onExit.run(); return; }
        if (idx + d >= pages.length) {
            prefs.edit().remove("kalandOldal").remove("kalandIdo").apply();
            onExit.run();
            return;
        }
        go(idx + d);
    }

    private android.media.MediaPlayer player(int res) {
        android.media.MediaPlayer m = android.media.MediaPlayer.create(ctx, res);
        if (m != null) { m.setLooping(true); m.setVolume(0, 0); }
        return m;
    }

    /** Átvált a másik dallamra (vagy ugyanazon marad), és halkan felhangosít a kért szintre. */
    private void music(android.media.MediaPlayer m, float vol) {
        if (m == null) return;
        if (current != m) {
            if (current != null) { try { current.pause(); } catch (Exception ignored) {} }
            current = m;
            curVol = 0;
            current.setVolume(0, 0);
        }
        targetVol = vol;
        if (vol > 0 && !current.isPlaying()) current.start();
        h2.removeCallbacks(fader);
        h2.post(fader);
    }

    private TextView roundBtn(String s, int size, int fill, int stroke) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(size * 0.4f);
        t.setTextColor(0xFFFFF4D6);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(fill);
        bg.setStroke((int) (2 * dp), stroke);
        t.setBackground(bg);
        t.setElevation(6 * dp);
        return t;
    }

    private void go(int i) {
        idx = i;
        prefs.edit().putInt("kalandOldal", i).putLong("kalandIdo", System.currentTimeMillis()).apply();
        h.removeCallbacksAndMessages(null);
        h2.removeCallbacksAndMessages(null);
        stopProp();
        muse.setDancing(false);
        root.setKeepScreenOn(true);
        Page p = pages[i];
        moon.setVisibility(View.GONE);
        next.setVisibility(View.VISIBLE);
        next.setText("➜");
        prop.setVisibility(View.GONE);
        prop.setScaleX(1); prop.setScaleY(1); prop.setRotation(0); prop.setTranslationY(0);
        if (p.type == STORY) {
            storyScroll.setVisibility(View.VISIBLE);
            caption.setVisibility(View.GONE);
            storyText.setText(p.text);
            storyScroll.scrollTo(0, 0);
            h.postDelayed(() -> muse.cheer(true), 400);
            music(mpMese, 0.35f);
        } else if (p.type == TASK) {
            storyScroll.setVisibility(View.GONE);
            caption.setVisibility(View.VISIBLE);
            caption.setText(p.text);
            h.postDelayed(() -> startTask(p), 150); // előbb kapja meg az új méretét
            music(mpFeladat, 0.7f);
        } else {
            storyScroll.setVisibility(View.GONE);
            caption.setVisibility(View.VISIBLE);
            caption.setText("Küldetés teljesítve! 🌟");
            next.setVisibility(View.GONE);
            moon.setVisibility(View.VISIBLE);
            h.postDelayed(() -> muse.doAction(MuseView.A_CHEER), 400);
            music(mpFeladat, 0.6f);
        }
    }

    // ------------------------------------------------------------ feladatok

    private void placeProp(String s, float ix, float iy, float sizeImg) {
        float[] pt = muse.toView(ix, iy);
        float px = sizeImg * pt[2];
        prop.setText(s);
        prop.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
        prop.setVisibility(View.VISIBLE);
        prop.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        prop.setPivotX(prop.getMeasuredWidth() / 2f);
        prop.setPivotY(prop.getMeasuredHeight() / 2f);
        prop.setX(pt[0] - prop.getMeasuredWidth() / 2f);
        prop.setY(pt[1] - prop.getMeasuredHeight() / 2f);
    }

    private void startTask(Page p) {
        switch (p.task) {
            case T_FOG: // fogkefe a szája mellett, sikál, a kis sárkány közben táncol
                placeProp("🪥", 640, 470, 190);
                prop.setPivotX(prop.getMeasuredWidth() * 0.2f);
                wiggle(ObjectAnimator.ofFloat(prop, "rotation", -18f, 18f), 170);
                muse.setDancing(true);
                break;
            case T_WC: // csendben, buborékokat fúj, néha kikukucskál
                placeProp("🤫", 760, 330, 210);
                wiggle(ObjectAnimator.ofFloat(prop, "translationY", prop.getTranslationY(), prop.getTranslationY() - 12 * dp), 900);
                loop(new int[]{MuseView.A_BUBBLES, -1, MuseView.A_BUTTERFLY, -1}, 4200);
                break;
            case T_PELUS: // szupererő: ugrál, csillagok
                placeProp("💪", 820, 520, 230);
                wiggle(ObjectAnimator.ofFloat(prop, "rotation", -12f, 12f), 420);
                loop(new int[]{MuseView.A_JUMP, MuseView.A_STARS, MuseView.A_JUMP, MuseView.A_SPIN}, 2600);
                break;
            case T_PIZSAMA: // elefántsapka a fején, forog és szívecskéz
                placeProp("🐘", 511, 120, 260);
                wiggle(ObjectAnimator.ofFloat(prop, "rotation", -8f, 8f), 650);
                loop(new int[]{MuseView.A_HEARTS, MuseView.A_SPIN, MuseView.A_JUMP}, 3600);
                break;
        }
    }

    private void wiggle(ObjectAnimator a, long ms) {
        a.setDuration(ms);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.start();
        propAnim = a;
    }

    private void stopProp() { if (propAnim != null) { propAnim.cancel(); propAnim = null; } }

    /** Mozdulatok körbe-körbe; -1 = integet. */
    private void loop(int[] acts, long every) {
        final int[] k = {0};
        Runnable r = new Runnable() {
            @Override public void run() {
                int a = acts[k[0]++ % acts.length];
                if (a < 0) muse.cheer(true); else muse.doAction(a);
                h.postDelayed(this, every);
            }
        };
        h.postDelayed(r, 300);
    }

    // ------------------------------------------------------------ jó éjt

    private void goodNight() {
        h.removeCallbacksAndMessages(null);
        moon.setVisibility(View.GONE);
        muse.goToSleep();
        music(mpMese, 0.3f);
        h2.postDelayed(() -> { targetVol = 0; h2.removeCallbacks(fader); slowFade(); }, 6000);
        caption.setText("Jó éjt, Anna kapitány! 🌙");
        next.setText("✓");
        root.setKeepScreenOn(false); // jó éjt után a képernyő is elaludhat
        next.setVisibility(View.VISIBLE);
    }

    /** Jó éjt után lassan elhalkul. */
    private void slowFade() {
        if (current == null) return;
        curVol = Math.max(0, curVol - 0.01f);
        float v = muted ? 0 : curVol;
        try { current.setVolume(v, v); } catch (Exception ignored) {}
        if (curVol > 0) h2.postDelayed(this::slowFade, 120);
        else { try { current.pause(); } catch (Exception ignored) {} }
    }

    public void resume() {
        if (current != null && targetVol > 0 && !muted) { try { current.start(); } catch (Exception ignored) {} }
    }

    public void pause() {
        if (current != null) { try { current.pause(); } catch (Exception ignored) {} }
    }

    public void destroy() {
        h.removeCallbacksAndMessages(null);
        h2.removeCallbacksAndMessages(null);
        stopProp();
        if (mpMese != null) mpMese.release();
        if (mpFeladat != null) mpFeladat.release();
        current = null;
    }
}
