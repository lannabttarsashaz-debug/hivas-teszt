package hu.lanna.muse;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Esti kaland – demó: mese oldalak (anya felolvassa), tovább nyíl,
 * utána Muse együtt csinálja a feladatot Annával.
 */
public class KalandActivity extends Activity {

    private static final int STORY = 0, TASK = 1, GIFT = 2;

    private static final class Page {
        final int type; final String text; final String prop; final int task;
        Page(int type, String text, String prop, int task) { this.type = type; this.text = text; this.prop = prop; this.task = task; }
    }

    private static final int T_FOG = 1, T_WC = 2, T_PELUS = 3, T_PIZSAMA = 4;

    private final Page[] pages = {
            new Page(STORY, Mese.INDULAS, null, 0),
            new Page(STORY, Mese.FOGMOSAS, null, 0),
            new Page(TASK, "Töltjük a sárkányautót!\nSikálás a kis sárkánnyal!", "🪥", T_FOG),
            new Page(STORY, Mese.WC, null, 0),
            new Page(TASK, "Psszt! Elbújunk a titkos bázison…", "🤫", T_WC),
            new Page(STORY, Mese.PELUS, null, 0),
            new Page(TASK, "Varázspelus fel! Szupererő!", "💪", T_PELUS),
            new Page(STORY, Mese.PIZSAMA, null, 0),
            new Page(TASK, "Elefántjelmez fel!\nTö-tööö!", "🐘", T_PIZSAMA),
            new Page(STORY, Mese.VEGE, null, 0),
            new Page(GIFT, null, null, 0),
    };

    private int idx;
    private MuseView muse;
    private FrameLayout museFrame;
    private ScrollView storyScroll;
    private TextView storyText, caption, prop, next, back, moon;
    private ObjectAnimator propAnim;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int giftState; // 0 = doboz, 1 = kinyílt, 2 = alszik
    private float dp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dp = getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF1B1038);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        museFrame = new FrameLayout(this);
        muse = new MuseView(this, true);
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        museFrame.addView(muse, new FrameLayout.LayoutParams(-1, -1));

        caption = new TextView(this);
        caption.setTextSize(26);
        caption.setTextColor(0xFFFFF4D6);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        caption.setGravity(Gravity.CENTER);
        caption.setShadowLayer(8, 0, 2, 0xFF000000);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        cl.topMargin = (int) (40 * dp);
        cl.leftMargin = cl.rightMargin = (int) (16 * dp);
        museFrame.addView(caption, cl);

        prop = new TextView(this);
        prop.setGravity(Gravity.CENTER);
        prop.setIncludeFontPadding(false);
        museFrame.addView(prop, new FrameLayout.LayoutParams(-2, -2));
        prop.setOnClickListener(v -> giftTap());

        col.addView(museFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        storyScroll = new ScrollView(this);
        GradientDrawable card = new GradientDrawable();
        card.setColor(0xF02A1B4D);
        card.setCornerRadii(new float[]{28 * dp, 28 * dp, 28 * dp, 28 * dp, 0, 0, 0, 0});
        card.setStroke((int) (2 * dp), 0x66D8B76A);
        storyScroll.setBackground(card);
        storyText = new TextView(this);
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
        next.setOnClickListener(v -> go(idx + 1));

        back = roundBtn("←", 52, 0x553D2A6B, 0x99D8B76A);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams((int) (52 * dp), (int) (52 * dp), Gravity.BOTTOM | Gravity.START);
        bl.leftMargin = bl.bottomMargin = (int) (30 * dp);
        root.addView(back, bl);
        back.setOnClickListener(v -> { if (idx > 0) go(idx - 1); });

        moon = roundBtn("🌙", 84, 0xFF3D2A6B, 0xFFFFE9A8);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams((int) (84 * dp), (int) (84 * dp), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        ml.bottomMargin = (int) (24 * dp);
        root.addView(moon, ml);
        moon.setOnClickListener(v -> goodNight());

        setContentView(root);
        go(0);
    }

    private TextView roundBtn(String s, int size, int fill, int stroke) {
        TextView t = new TextView(this);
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
        if (i >= pages.length) { finish(); return; }
        idx = i;
        h.removeCallbacksAndMessages(null);
        stopProp();
        muse.setDancing(false);
        Page p = pages[i];
        back.setVisibility(i > 0 ? View.VISIBLE : View.INVISIBLE);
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
        } else if (p.type == TASK) {
            storyScroll.setVisibility(View.GONE);
            caption.setVisibility(View.VISIBLE);
            caption.setText(p.text);
            muse.post(() -> startTask(p));
        } else {
            storyScroll.setVisibility(View.GONE);
            caption.setVisibility(View.VISIBLE);
            caption.setText("Nyisd ki Pötyi ajándékát!");
            next.setVisibility(View.GONE);
            giftState = 0;
            muse.post(this::showGiftBox);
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
        prop.setX(pt[0] - prop.getMeasuredWidth() / 2f);
        prop.setY(pt[1] - prop.getMeasuredHeight() / 2f);
    }

    private void startTask(Page p) {
        switch (p.task) {
            case T_FOG: // fogkefe a szája mellett, sikál, Muse közben táncol
                placeProp("🪥", 640, 470, 190);
                prop.setPivotX(prop.getMeasuredWidth() * 0.2f);
                wiggle(ObjectAnimator.ofFloat(prop, "rotation", -18f, 18f), 170);
                muse.setDancing(true);
                break;
            case T_WC: // csendben, buborékokat fúj, néha kikukucskál
                placeProp("🤫", 760, 330, 210);
                wiggle(ObjectAnimator.ofFloat(prop, "translationY", 0, -12 * dp), 900);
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

    // ------------------------------------------------------------ ajándék

    private void showGiftBox() {
        muse.cheer(false);
        placeProp("🎁", 1180, 560, 380);
        float[] pt = muse.toView(0, 0);
        // ha nem fér ki jobbra, kerüljön középre lent
        if (prop.getX() + prop.getMeasuredWidth() > museFrame.getWidth()) {
            prop.setX((museFrame.getWidth() - prop.getMeasuredWidth()) / 2f);
            prop.setY(museFrame.getHeight() - prop.getMeasuredHeight() - 120 * dp);
        }
        ObjectAnimator a = ObjectAnimator.ofFloat(prop, "scaleX", 1f, 1.12f);
        a.addUpdateListener(v -> prop.setScaleY((float) v.getAnimatedValue()));
        wiggle(a, 520);
    }

    private void giftTap() {
        if (idx != pages.length - 1 || giftState != 0) return;
        giftState = 1;
        stopProp();
        prop.setText("🐘");
        prop.setScaleX(0.2f); prop.setScaleY(0.2f);
        prop.animate().scaleX(1.15f).scaleY(1.15f).rotationBy(360).setDuration(700).start();
        caption.setText("Pötyi plüss elefántja!\nMostantól a kis sárkány ágya mellett lakik.");
        muse.doAction(MuseView.A_HEARTS);
        h.postDelayed(() -> muse.doAction(MuseView.A_STARS), 3300);
        h.postDelayed(() -> moon.setVisibility(View.VISIBLE), 1500);
    }

    private void goodNight() {
        giftState = 2;
        h.removeCallbacksAndMessages(null);
        moon.setVisibility(View.GONE);
        muse.goToSleep();
        caption.setText("Küldetés teljesítve!\nJó éjt, Anna kapitány! 🌙");
        next.setText("✓");
        next.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        stopProp();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
