package hu.lanna.muse;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;

/**
 * A kék, csillagos nézet (az appban és a lebegő ablakban is ez van).
 * Alul: 🌙 alvás, ♪ tánc, 🎲 Kockakaland, ⏳ esti rutin.
 * Fent: 🍎 almakosár (etetés), 🧰 kincsesláda a megnyert ajándékokkal.
 */
public class KekNezet {

    private final Context ctx;
    private final FrameLayout root;
    private final MuseView muse;
    private final TextView moon, dance, appleBtn, prop;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final float dp;
    private final LinearLayout bar;
    private FrameLayout panel;
    private View nezo;
    private ObjectAnimator propAnim;
    private boolean appleFlying;  // egyszerre egy alma repül
    private long eatingUntil;

    public KekNezet(Context c, Runnable onDice, Runnable onRutin) {
        ctx = c;
        dp = ctx.getResources().getDisplayMetrics().density;
        root = new FrameLayout(ctx);
        muse = new MuseView(ctx, true);
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
            if (muse.hitsHeld(e.getX(), e.getY())) muse.setHeld(null, false); // a kezében lévő ajándékra bökve leteszi
            else if (muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        root.addView(muse, new FrameLayout.LayoutParams(-1, -1));

        prop = new TextView(ctx);
        prop.setGravity(Gravity.CENTER);
        prop.setIncludeFontPadding(false);
        prop.setVisibility(View.GONE);
        root.addView(prop, new FrameLayout.LayoutParams(-2, -2));

        // gombsor alul
        bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER);
        moon = button("🌙", 28);
        dance = button("♪", 28);
        TextView dice = button("🎲", 28);
        TextView rutin = button("⏳", 28);
        moon.setOnClickListener(v -> {
            stopTool(); // egy félbehagyott eszköz ne ébressze fel később
            boolean asleep = muse.toggleSleep();
            resetButtons();
            style(moon, asleep);
            root.setKeepScreenOn(!asleep); // ha alszik, a képernyő is elaludhat
        });
        dance.setOnClickListener(v -> {
            stopTool();
            boolean on = muse.toggleDance();
            resetButtons();
            style(dance, on);
            dance.setText(on ? "♫" : "♪");
        });
        dice.setOnClickListener(v -> onDice.run());
        rutin.setOnClickListener(v -> onRutin.run());
        for (TextView t : new TextView[]{moon, dance, dice, rutin}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(68), px(68));
            lp.leftMargin = lp.rightMargin = px(9);
            bar.addView(t, lp);
        }
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        blp.bottomMargin = px(40);
        root.addView(bar, blp);

        // almakosár bal fent, eszköztár jobb fent
        appleBtn = button("🍎", 22);
        appleBtn.setTextColor(0xFFFFF4D6);
        GradientDrawable ab = new GradientDrawable();
        ab.setColor(0x553D2A6B);
        ab.setCornerRadius(px(30));
        ab.setStroke(px(2), 0x99D8B76A);
        appleBtn.setBackground(ab);
        appleBtn.setPadding(px(14), 0, px(16), 0);
        appleBtn.setOnClickListener(v -> feed());
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(-2, px(58), Gravity.TOP | Gravity.START);
        alp.leftMargin = px(16);
        alp.topMargin = px(44);
        root.addView(appleBtn, alp);
        TextView tools = button("🧰", 26);
        tools.setOnClickListener(v -> openBoard());
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(px(62), px(62), Gravity.TOP | Gravity.END);
        tlp.rightMargin = px(16);
        tlp.topMargin = px(42);
        root.addView(tools, tlp);

        root.setKeepScreenOn(true);
        refresh();
    }

    /** A „Táncoló kis sárkány” parancsikonhoz: rögtön táncolni kezd. */
    public void startDance() { dance.performClick(); }

    public View getView() { return root; }

    /** Frissíti az almák számát (pl. a Kockakaland után). */
    public void refresh() { appleBtn.setText("🍎 " + Gyujtes.apples(ctx)); }

    /** Az ajándékréteg üzenetsávja alul van: a gombok addig feljebb csúsznak. */
    public void ajandekUzenet(String s) { bar.setTranslationY(s == null ? 0 : -px(70)); }

    public void ajandekOrom() { if (!muse.isSleepLocked()) muse.doAction(MuseView.A_CHEER); }

    /** Vissza gomb: bezárja a táblát, ha nyitva van. */
    public boolean back() {
        if (nezo != null) { closeNezo(); return true; }
        if (panel != null) { closeBoard(); return true; }
        return false;
    }

    public void destroy() { stopTool(); }

    /** Hold és tánc gomb alaphelyzetbe. */
    private void resetButtons() {
        style(moon, false);
        style(dance, false);
        dance.setText("♪");
        root.setKeepScreenOn(true);
    }

    /** A folyamatban lévő eszköz vagy alma eltűnik, a hozzá időzített mozdulatok is elmaradnak. */
    private void stopTool() {
        h.removeCallbacksAndMessages(null);
        if (propAnim != null) { propAnim.cancel(); propAnim = null; }
        prop.animate().cancel();
        prop.setVisibility(View.GONE);
        appleFlying = false;
    }

    private int px(float d) { return (int) (d * dp); }

    private TextView button(String s, int size) {
        TextView t = new TextView(ctx);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(size);
        t.setTextColor(0xFFFFF4D6);
        t.setText(s);
        t.setElevation(6 * dp);
        style(t, false);
        return t;
    }

    private void style(TextView t, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(on ? 0xFFD8A53A : 0x553D2A6B);
        bg.setStroke((int) (2 * dp), on ? 0xFFFFE9A8 : 0x99D8B76A);
        t.setBackground(bg);
    }

    // ------------------------------------------------------------ etetés

    private void feed() {
        // alszik, vagy még az előzőt eszi: az alma a kosárban marad
        if (muse.isSleepLocked()) { shakeBasket(); return; }
        if (appleFlying || SystemClock.uptimeMillis() < eatingUntil) return;
        resetButtons();
        if (Gyujtes.apples(ctx) <= 0) { // nincs alma: elgondolkodik
            muse.doAction(MuseView.A_THINK);
            shakeBasket();
            return;
        }
        // az alma a kosárból a szájához repül; csak akkor fogy el, amikor tényleg megeszi
        flyProp("🍎", 60, 600, 470, () -> {
            appleFlying = false;
            prop.setVisibility(View.GONE);
            if (!Gyujtes.useApple(ctx)) return;
            refresh();
            eatingUntil = SystemClock.uptimeMillis() + 2600;
            muse.eat();
        });
        appleFlying = true;
    }

    private void shakeBasket() {
        appleBtn.animate().translationX(px(8)).setDuration(60).withEndAction(() ->
                appleBtn.animate().translationX(-px(8)).setDuration(60).withEndAction(() ->
                        appleBtn.animate().translationX(0).setDuration(60).start()).start()).start();
    }

    // ------------------------------------------------------------ kincsesláda

    private void openBoard() {
        if (panel != null) return;
        panel = new FrameLayout(ctx);
        panel.setBackgroundColor(0xF01B1038);
        panel.setClickable(true);
        ScrollView sv = new ScrollView(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(12), px(44), px(12), px(40));
        sv.addView(box);

        // a következő ajándék doboza a csillagokkal
        LinearLayout next = new LinearLayout(ctx);
        next.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout gift = new FrameLayout(ctx);
        for (int r : new int[]{R.drawable.aj_doboz, R.drawable.aj_fedel}) {
            ImageView i = new ImageView(ctx);
            i.setImageResource(r);
            gift.addView(i, new FrameLayout.LayoutParams(-1, -1));
        }
        next.addView(gift, new LinearLayout.LayoutParams(px(64), px(64)));
        TextView st = new TextView(ctx);
        st.setText(Gyujtes.csillagok(ctx));
        st.setTextSize(24);
        st.setTextColor(0xFFFFE27A);
        st.setPadding(px(10), 0, 0, 0);
        next.addView(st);
        box.addView(next, new LinearLayout.LayoutParams(-2, px(76)));

        // az ajándékok nagy képeken, a legújabb elöl
        List<Ajandek.Kep> l = Ajandek.lista(ctx);
        Collections.sort(l, (a, b) -> Long.compare(b.ido, a.ido));
        int w = root.getWidth() > 0 ? root.getWidth() : ctx.getResources().getDisplayMetrics().widthPixels;
        int cols = Math.max(2, w / px(210)), size = (w - px(24)) / cols - px(12);
        GridLayout grid = new GridLayout(ctx);
        grid.setColumnCount(cols);
        for (Ajandek.Kep k : l) {
            if (k.uj) continue; // a kibontatlan maradjon meglepetés
            ImageView im = new ImageView(ctx);
            im.setImageBitmap(Ajandek.kep(ctx, k, true));
            im.setScaleType(k.atlatszo ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            GradientDrawable cb = new GradientDrawable();
            cb.setColor(0xFF4A3B8C);
            cb.setCornerRadius(px(22));
            im.setBackground(cb);
            im.setClipToOutline(true);
            FrameLayout cell = new FrameLayout(ctx);
            GradientDrawable fr = new GradientDrawable();
            fr.setColor(0xFFFFD45A);
            fr.setCornerRadius(px(25));
            cell.setBackground(fr);
            cell.setPadding(px(3), px(3), px(3), px(3));
            cell.addView(im, new FrameLayout.LayoutParams(-1, -1));
            cell.setContentDescription(AjandekReteg.nev(k));
            cell.setOnClickListener(v -> openGift(k));
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = gp.height = size;
            gp.setMargins(px(6), px(6), px(6), px(6));
            grid.addView(cell, gp);
        }
        box.addView(grid, new LinearLayout.LayoutParams(-2, -2));

        // amit az ajándékok előtt nyert: egy kisebb sorban megmaradt
        int regi = Gyujtes.regi(ctx);
        if (regi > 0) {
            GridLayout old = new GridLayout(ctx);
            old.setColumnCount(Math.max(5, w / px(76)));
            old.setPadding(0, px(14), 0, 0);
            for (int i = 0; i < regi; i++) {
                final int k = i;
                TextView t = new TextView(ctx);
                t.setText(Gyujtes.EMOJI[i]);
                t.setTextSize(28);
                t.setGravity(Gravity.CENTER);
                t.setTextColor(0xFFFFFFFF);
                GradientDrawable cb = new GradientDrawable();
                cb.setColor(0xFF4A3B8C);
                cb.setCornerRadius(px(16));
                t.setBackground(cb);
                t.setOnClickListener(v -> { closeBoard(); useTool(k); });
                GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
                gp.width = gp.height = px(56);
                gp.setMargins(px(4), px(4), px(4), px(4));
                old.addView(t, gp);
            }
            box.addView(old, new LinearLayout.LayoutParams(-2, -2));
        }

        panel.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        TextView close = button("✕", 22);
        close.setOnClickListener(v -> closeBoard());
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(px(54), px(54), Gravity.TOP | Gravity.END);
        xp.topMargin = px(44);
        xp.rightMargin = px(16);
        panel.addView(close, xp);
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        panel.setElevation(px(8));
    }

    /** Egy ajándék nagyban; a kis sárkány gombbal odaadható neki. */
    private void openGift(Ajandek.Kep k) {
        Bitmap b = Ajandek.kep(ctx, k, false);
        if (b == null || nezo != null) return;
        FrameLayout f = new FrameLayout(ctx);
        f.addView(new KepNezo(ctx, b, k.atlatszo, null, this::closeNezo), new FrameLayout.LayoutParams(-1, -1));
        TextView give = button("🐉", 38);
        style(give, true);
        give.setOnClickListener(v -> {
            closeNezo();
            closeBoard();
            stopTool();
            resetButtons();
            if (muse.isSleepLocked()) muse.toggleSleep();
            muse.setHeld(b, !k.atlatszo);
            muse.doAction(MuseView.A_HEARTS);
        });
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(px(84), px(84), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        gp.bottomMargin = px(56);
        f.addView(give, gp);
        TextView name = new TextView(ctx); // a ChatGPT-nek és a szülőnek
        name.setText("🎁 Anna ezt az ajándékot nézi: " + AjandekReteg.nev(k));
        name.setTextSize(13);
        name.setTextColor(0xFFFFFFFF);
        name.setBackgroundColor(0xFF2A1B4D);
        name.setPadding(px(12), px(7), px(12), px(9));
        f.addView(name, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        nezo = f;
        root.addView(f, new FrameLayout.LayoutParams(-1, -1));
        f.setElevation(px(10));
    }

    private void closeNezo() {
        if (nezo != null) root.removeView(nezo);
        nezo = null;
    }

    private void closeBoard() {
        if (panel == null) return;
        root.removeView(panel);
        panel = null;
    }

    // ------------------------------------------------------------ régi eszközök

    /** Egy eszköz használata: odarepül a kis sárkányhoz, és ő reagál rá. */
    private void useTool(int i) {
        resetButtons();
        if (muse.isSleepLocked()) muse.toggleSleep();
        String e = Gyujtes.EMOJI[i];
        switch (i) {
            case 0: // fésű: a fején ide-oda
                flyProp(e, 150, 511, 190, () -> { wiggle("translationX", -px(30), px(30), 260, 3200); muse.doAction(MuseView.A_STARS); hideLater(3300); });
                break;
            case 1: // szappan: dörzsölés, buborékok
                flyProp(e, 160, 511, 640, () -> { wiggle("rotation", -25, 25, 220, 3600); muse.doAction(MuseView.A_BUBBLES); hideLater(3700); });
                break;
            case 2: // fogkefe: a szájánál sikál
                flyProp(e, 150, 650, 470, () -> { wiggle("rotation", -20, 20, 140, 3400); muse.doAction(MuseView.A_NOD); h.postDelayed(() -> muse.doAction(MuseView.A_STARS), 3000); hideLater(3500); });
                break;
            case 3: // cumisüveg: iszik
                flyProp(e, 150, 640, 470, () -> { prop.setRotation(-35); muse.eat(); hideLater(2700); });
                break;
            case 4: // plüssmaci: megöleli
                flyProp(e, 200, 720, 700, () -> { muse.doAction(MuseView.A_HEARTS); wiggle("rotation", -8, 8, 500, 4000); hideLater(4200); });
                break;
            case 5: // ragtapasz: az arcára, puszi
                flyProp(e, 110, 390, 470, () -> { muse.doAction(MuseView.A_HEARTS); hideLater(10000); });
                break;
            case 6: // masni: a fejére
                flyProp(e, 170, 650, 150, () -> { muse.cheer(false); h.postDelayed(() -> muse.doAction(MuseView.A_HEARTS), 1500); hideLater(15000); });
                break;
            case 7: // lufi: felszáll vele
                flyProp(e, 210, 860, 300, () -> { muse.doAction(MuseView.A_FLY); wiggle("translationY", -px(40), 0, 900, 4300); hideLater(4400); });
                break;
            case 8: // labda: pattog, ugrál vele
                flyProp(e, 160, 830, 900, () -> {
                    wiggle("translationY", -px(120), 0, 380, 4000);
                    for (int k = 0; k < 3; k++) h.postDelayed(() -> muse.doAction(MuseView.A_JUMP), 300 + k * 1300L);
                    hideLater(4100);
                });
                break;
            case 9: // fürdőkád: habfürdő
                flyProp(e, 330, 511, 900, () -> { muse.doAction(MuseView.A_BUBBLES); h.postDelayed(() -> muse.doAction(MuseView.A_BUBBLES), 4000); hideLater(8000); });
                break;
            case 10: // pizsizokni: a lábára
                flyProp(e, 150, 511, 950, () -> { muse.doAction(MuseView.A_HEARTS); hideLater(10000); });
                break;
            case 11: // esernyő: eső helyett hó esik, de ő száraz marad
                flyProp(e, 300, 511, 40, () -> { muse.doAction(MuseView.A_SNOW); hideLater(7000); });
                break;
            case 12: // mesekönyv: figyel, aztán szívecskék
                flyProp(e, 190, 760, 820, () -> { muse.doAction(MuseView.A_THINK); h.postDelayed(() -> muse.doAction(MuseView.A_HEARTS), 2800); hideLater(6000); });
                break;
            case 13: // ágyacska: lefekszik aludni
                flyProp(e, 330, 511, 930, () -> { muse.goToSleep(); h.postDelayed(() -> muse.cheer(true), 8000); hideLater(8000); });
                break;
            default: // éjjeli lámpa: csillagok, aztán elalszik
                flyProp(e, 190, 880, 720, () -> { muse.doAction(MuseView.A_STARS); h.postDelayed(muse::goToSleep, 2600); h.postDelayed(() -> muse.cheer(true), 10000); hideLater(10000); });
                break;
        }
    }

    /** Az eszköz (emoji) alulról odarepül a kép (1024×1024) egy pontjára, aztán lefut a teendő. */
    private void flyProp(String emoji, float sizeImg, float ix, float iy, Runnable arrived) {
        stopTool();
        float[] pt = muse.toView(ix, iy);
        prop.setText(emoji);
        prop.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(px(36), sizeImg * pt[2]));
        prop.setRotation(0);
        prop.setAlpha(1f);
        prop.setScaleX(0.4f);
        prop.setScaleY(0.4f);
        prop.setVisibility(View.VISIBLE);
        prop.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        float tx = pt[0] - prop.getMeasuredWidth() / 2f, ty = pt[1] - prop.getMeasuredHeight() / 2f;
        // a végső helyet a margók adják, így a mozgatások (translation) 0 körül ingadozhatnak
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) prop.getLayoutParams();
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = (int) tx;
        lp.topMargin = (int) ty;
        prop.setLayoutParams(lp);
        prop.setTranslationX(root.getWidth() / 2f - prop.getMeasuredWidth() / 2f - tx);
        prop.setTranslationY(root.getHeight() - px(150) - ty);
        prop.animate().translationX(0).translationY(0).scaleX(1).scaleY(1).setDuration(650)
                .withEndAction(() -> { if (arrived != null) arrived.run(); }).start();
    }

    private void wiggle(String what, float a, float b, long ms, long total) {
        if (propAnim != null) propAnim.cancel();
        propAnim = ObjectAnimator.ofFloat(prop, what, a, b);
        propAnim.setDuration(ms);
        propAnim.setRepeatCount(ValueAnimator.INFINITE);
        propAnim.setRepeatMode(ValueAnimator.REVERSE);
        propAnim.start();
        h.postDelayed(() -> { if (propAnim != null) { propAnim.cancel(); propAnim = null; prop.setRotation(0); } }, total);
    }

    private void hideLater(long ms) {
        h.postDelayed(() -> prop.animate().alpha(0).setDuration(400).withEndAction(() -> prop.setVisibility(View.GONE)).start(), ms);
    }
}
