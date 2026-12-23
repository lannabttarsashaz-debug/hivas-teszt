package hu.lanna.muse;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Esti rutin: fent a kis sárkány és a homokóra, alatta a teendők képes gombokon,
 * legalul az üzenet a ChatGPT-nek (a képernyőmegosztáson olvassa, és ez alapján vezeti az estét).
 * Indulás előtt a képre bökve lehet ki- vagy bekapcsolni, mi legyen ma este.
 * Nem Activity, hanem nézet: a lebegő ablakban és az appban is mehet.
 */
public class RutinNezet {

    private static final int COLS = 3;

    private final Context ctx;
    private final Runnable onExit, onEdit, onChange;
    private final FrameLayout root, stage;
    private final MuseView muse;
    private final ImageView prop;
    private final HomokoraView ora;
    private final ScrollView scroll;
    private final GridLayout grid;
    private final TextView action, chat, music;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final float dp;
    private ObjectAnimator propAnim;
    private FrameLayout gate;
    private MediaPlayer player;
    private int playerRes;
    private boolean night; // elköszöntek, a kis sárkány alszik

    /** exit: vissza a kék nézetbe; edit: szerkesztő megnyitása; change: változott az állás (az értesítésnek). */
    public RutinNezet(Context c, Runnable exit, Runnable edit, Runnable change) {
        ctx = c;
        onExit = exit;
        onEdit = edit;
        onChange = change;
        dp = ctx.getResources().getDisplayMetrics().density;

        root = new FrameLayout(ctx);
        root.setBackgroundColor(0xFF1B1038);
        root.setKeepScreenOn(true);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // ---- színpad: sárkány, homokóra, gombok
        stage = new FrameLayout(ctx);
        muse = new MuseView(ctx, true);
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && !night && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        stage.addView(muse, new FrameLayout.LayoutParams(-1, -1));
        prop = new ImageView(ctx);
        prop.setVisibility(View.GONE);
        stage.addView(prop, new FrameLayout.LayoutParams(1, 1));

        ora = new HomokoraView(ctx);
        FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(px(66), px(98), Gravity.TOP | Gravity.START); // a vissza gomb alatt, nem takarja a sárkányt
        ol.leftMargin = px(4);
        ol.topMargin = px(92);
        stage.addView(ora, ol);

        TextView back = circle("‹", 24, 0x553D2A6B, 0x99D8B76A);
        back.setOnClickListener(v -> onExit.run());
        addCorner(back, 46, Gravity.TOP | Gravity.START, 14, 40);
        TextView pencil = circle("✏️", 18, 0x553D2A6B, 0x99D8B76A);
        pencil.setOnClickListener(v -> askParent(true, onEdit));
        addCorner(pencil, 46, Gravity.TOP | Gravity.END, 14, 40);
        music = circle(Rutin.nema(ctx) ? "🔇" : "🎵", 18, 0x553D2A6B, 0x99D8B76A);
        music.setOnClickListener(v -> {
            Rutin.setNema(ctx, !Rutin.nema(ctx));
            music.setText(Rutin.nema(ctx) ? "🔇" : "🎵");
            playMusic();
        });
        addCorner(music, 46, Gravity.TOP | Gravity.END, 68, 40);

        action = circle("", 34, 0xFFD8A53A, 0xFFFFE9A8);
        action.setElevation(px(6));
        action.setOnClickListener(v -> act());
        addCorner(action, 78, Gravity.BOTTOM | Gravity.END, 14, 10);
        col.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ---- a teendők képei
        scroll = new ScrollView(ctx) {
            @Override protected void onMeasure(int w, int hs) { // sok feladatnál görgethető, a sárkánynak is marad hely
                int max = (int) (root.getHeight() * 0.42f);
                super.onMeasure(w, max > 0 ? MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST) : hs);
            }
        };
        grid = new GridLayout(ctx);
        grid.setColumnCount(COLS);
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL);
        scroll.addView(grid, gl);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = px(4);
        col.addView(scroll, sl);

        // ---- üzenet a ChatGPT-nek
        chat = new TextView(ctx);
        chat.setTextSize(13);
        chat.setTextColor(0xFFFFFFFF);
        chat.setBackgroundColor(0xFF2A1B4D);
        chat.setPadding(px(12), px(7), px(12), px(9));
        chat.setMaxLines(12);
        chat.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = px(6);
        col.addView(chat, cl);

        // méretváltozáskor (telefon nyitása-csukása) minden újra a helyére kerül
        root.addOnLayoutChangeListener((v, l, t, r, b, ol2, ot, or, ob) -> {
            if (r - l != or - ol2 || b - t != ob - ot) h.post(this::refresh);
        });
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol2, ot, or, ob) -> {
            if (r - l != or - ol2 || b - t != ob - ot) h.post(this::showProp);
        });

        h.postDelayed(() -> { if (!Rutin.fut(ctx)) muse.cheer(true); }, 500);
        h.postDelayed(ticker, 1000);
        refresh();
    }

    public View getView() { return root; }

    // ------------------------------------------------------------ segédek

    private int px(float d) { return (int) (d * dp); }

    private TextView circle(String s, int size, int fill, int stroke) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(0xFFFFF4D6);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        g.setStroke(px(2), stroke);
        t.setBackground(g);
        return t;
    }

    private void addCorner(View v, int size, int gravity, int side, int vertical) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(size), px(size), gravity);
        lp.leftMargin = lp.rightMargin = px(side);
        lp.topMargin = lp.bottomMargin = px(vertical);
        stage.addView(v, lp);
    }

    private GradientDrawable round(int fill, int stroke, int strokeDp, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(px(radius));
        g.setStroke(px(strokeDp), stroke);
        return g;
    }

    // ------------------------------------------------------------ megjelenítés

    /** Mindent újrarajzol a mentett állás szerint (szerkesztés után is ez fut). */
    public void refresh() {
        buildGrid();
        updateTexts();
        showProp();
        playMusic();
    }

    private void buildGrid() {
        grid.removeAllViews();
        int w = root.getWidth() > 0 ? root.getWidth() : ctx.getResources().getDisplayMetrics().widthPixels;
        int full = root.getHeight() > 0 ? root.getHeight() : ctx.getResources().getDisplayMetrics().heightPixels;
        int size = Math.max(px(64), Math.min((w - px(28)) / COLS - px(12), (int) (full * 0.15f)));
        boolean fut = Rutin.fut(ctx);
        Set<String> kimarad = Rutin.kimarad(ctx), kesz = Rutin.kesz(ctx);
        String most = Rutin.most(ctx);
        for (Rutin.Feladat f : fut ? Rutin.mai(ctx) : Rutin.lista(ctx)) {
            boolean off = !fut && kimarad.contains(f.id), done = fut && kesz.contains(f.id), now = fut && !done && f.id.equals(most);
            FrameLayout tile = new FrameLayout(ctx);
            tile.setBackground(round(now ? 0xFFFFF1C2 : 0xFFFFF8E6, now ? 0xFFFFB52E : 0xFF7FD8CB, now ? 5 : 2, 20));
            ImageView im = new ImageView(ctx);
            im.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap b = Rutin.kep(ctx, f);
            im.setImageBitmap(b);
            im.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(14)); }
            });
            im.setClipToOutline(true);
            int lab = px(17), in = px(7);
            FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(-1, -1);
            il.setMargins(in, in, in, lab + px(3));
            tile.addView(im, il);
            TextView name = new TextView(ctx); // apró felirat a szülőnek és a ChatGPT-nek
            name.setText(f.neve());
            name.setTextSize(10);
            name.setTextColor(0xFF3A2A5C);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(px(5), 0, px(5), 0);
            tile.addView(name, new FrameLayout.LayoutParams(-1, lab, Gravity.BOTTOM));
            if (done) {
                im.setAlpha(0.35f);
                TextView ok = circle("✓", 30, 0xEE3FA66B, 0xFFFFFFFF);
                tile.addView(ok, new FrameLayout.LayoutParams(px(52), px(52), Gravity.CENTER));
            }
            tile.setAlpha(off ? 0.3f : 1f);
            tile.setContentDescription(f.neve());
            tile.setOnClickListener(v -> tapTile(f.id));
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = size;
            gp.height = size;
            gp.setMargins(px(5), px(4), px(5), px(4));
            grid.addView(tile, gp);
        }
    }

    private void message(String s) { if (!s.contentEquals(chat.getText())) chat.setText(s); }

    private void updateTexts() {
        boolean fut = Rutin.fut(ctx);
        if (night) {
            message("🐉 JÓ ÉJT! A kis sárkány már alszik. Köszönj el halkan és röviden, többet ne kérdezz.");
            ora.setVisibility(View.GONE);
            action.setVisibility(View.GONE);
            return;
        }
        if (!fut) {
            message("🐉 Az esti rutin még nem indult el. A szülő a képekre bökve beállítja, mi legyen ma este, és a ▶ gombbal indít.");
            ora.set(1f, Rutin.perc(ctx) + "", false);
            action.setText("▶");
            action.setVisibility(Rutin.mai(ctx).isEmpty() ? View.GONE : View.VISIBLE);
            return;
        }
        message("🐉 " + Rutin.uzenet(ctx));
        int m = Rutin.hatra(ctx);
        ora.set((Rutin.vege(ctx) - System.currentTimeMillis()) / (Rutin.maPerc(ctx) * 60_000f), m > 0 ? m + "" : m == 0 ? "0" : "+" + (-m), true);
        if (Rutin.mindKesz(ctx)) { action.setText("🌙"); action.setVisibility(View.VISIBLE); }
        else { action.setText("✓"); action.setVisibility(current() != null ? View.VISIBLE : View.GONE); }
    }

    private boolean wasRunning;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            boolean fut = Rutin.fut(ctx);
            if (wasRunning && !fut && !night) refresh(); // 3 óra után magától lezárul
            else updateTexts();
            wasRunning = fut;
            h.postDelayed(this, 1000);
        }
    };

    private Rutin.Feladat current() {
        String most = Rutin.most(ctx);
        if (!Rutin.fut(ctx) || most == null || Rutin.kesz(ctx).contains(most)) return null;
        for (Rutin.Feladat f : Rutin.mai(ctx)) if (f.id.equals(most)) return f;
        return null;
    }

    /** Az épp zajló teendő képe a kis sárkány kezében billeg, ő pedig közben vele csinálja. */
    private void showProp() {
        if (propAnim != null) { propAnim.cancel(); propAnim = null; }
        h.removeCallbacks(together);
        Rutin.Feladat f = night ? null : current();
        if (f == null || stage.getHeight() < px(120)) { prop.setVisibility(View.GONE); return; }
        float[] pt = muse.toView(790, 690);
        int size = Math.max(px(56), (int) (300 * pt[2]));
        prop.setImageBitmap(Rutin.kep(ctx, f));
        prop.setLayoutParams(new FrameLayout.LayoutParams(size, size));
        prop.setTranslationX(pt[0] - size / 2f);
        prop.setTranslationY(pt[1] - size / 2f);
        prop.setPivotX(size / 2f);
        prop.setPivotY(size / 2f);
        prop.setVisibility(View.VISIBLE);
        propAnim = ObjectAnimator.ofFloat(prop, "rotation", -12f, 12f);
        propAnim.setDuration(420);
        propAnim.setRepeatCount(ValueAnimator.INFINITE);
        propAnim.setRepeatMode(ValueAnimator.REVERSE);
        propAnim.start();
        h.postDelayed(together, 400);
    }

    private final Runnable together = new Runnable() {
        @Override public void run() {
            int[] a = {MuseView.A_NOD, MuseView.A_HEARTS, MuseView.A_NOD, MuseView.A_STARS, MuseView.A_BUBBLES};
            muse.doAction(a[rnd.nextInt(a.length)]);
            h.postDelayed(this, 5000 + rnd.nextInt(3000));
        }
    };

    // ------------------------------------------------------------ gombok

    private void tapTile(String id) {
        if (night) return;
        if (!Rutin.fut(ctx)) { Rutin.valtKimarad(ctx, id); refresh(); return; }
        if (Rutin.kesz(ctx).contains(id)) { // tévedésből pipálták ki: visszavehető
            askParent(false, () -> { Rutin.setKesz(ctx, id, false); changed(); });
            return;
        }
        Rutin.setMost(ctx, id);
        changed();
    }

    private void act() {
        if (night) return;
        if (!Rutin.fut(ctx)) {
            Rutin.indit(ctx);
            wasRunning = true;
            muse.doAction(MuseView.A_CHEER);
            changed();
        } else if (Rutin.mindKesz(ctx)) {
            goodNight();
        } else {
            Rutin.Feladat f = current();
            if (f == null) return;
            askParent(false, () -> {
                Rutin.setKesz(ctx, f.id, true);
                Rutin.setMost(ctx, null);
                changed();
                sound(R.raw.h_jo);
                boolean all = Rutin.mindKesz(ctx);
                if (all) sound(R.raw.h_szint);
                muse.doAction(all ? MuseView.A_RAINBOW : MuseView.A_CHEER);
            });
        }
    }

    private void changed() { refresh(); onChange.run(); }

    private void goodNight() {
        night = true;
        Rutin.leallit(ctx);
        grid.removeAllViews();
        showProp();
        updateTexts();
        muse.goToSleep();
        root.setKeepScreenOn(false); // jó éjt után a képernyő is elaludhat
        playMusic();
        h.postDelayed(this::stopMusic, 60_000);
        onChange.run();
    }

    // ------------------------------------------------------------ szülői zár: egyszerű összeadás

    /** always: akkor is kérdez, ha a pipálásnál ki van kapcsolva a zár. */
    private void askParent(boolean always, Runnable ok) {
        if (gate != null) return;
        if (!always && !Rutin.zar(ctx)) { ok.run(); return; }
        int a = 5 + rnd.nextInt(5), b = 5 + rnd.nextInt(5); // az eredmény mindig kétjegyű
        gate = new FrameLayout(ctx);
        gate.setBackgroundColor(0xBB0E0820);
        gate.setOnClickListener(v -> closeGate());
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(16), px(12), px(16), px(14));
        box.setBackground(round(0xFF2B1F5C, 0xFFD8B76A, 2, 24));
        box.setClickable(true);
        TextView q = new TextView(ctx);
        q.setTextSize(28);
        q.setTextColor(0xFFFFF4D6);
        q.setTypeface(Typeface.DEFAULT_BOLD);
        q.setText(a + " + " + b + " = ?");
        q.setPadding(0, 0, 0, px(8));
        box.addView(q);
        GridLayout keys = new GridLayout(ctx);
        keys.setColumnCount(5);
        StringBuilder typed = new StringBuilder();
        for (int i = 1; i <= 10; i++) {
            int d = i % 10;
            TextView k = circle(String.valueOf(d), 20, 0xFF4A3B8C, 0xFF8E7BE0);
            k.setOnClickListener(v -> {
                typed.append(d);
                q.setText(a + " + " + b + " = " + typed);
                if (typed.length() < 2) return;
                boolean good = typed.toString().equals(String.valueOf(a + b));
                closeGate();
                if (good) ok.run();
            });
            GridLayout.LayoutParams kp = new GridLayout.LayoutParams();
            kp.width = kp.height = px(48);
            kp.setMargins(px(4), px(4), px(4), px(4));
            keys.addView(k, kp);
        }
        box.addView(keys);
        gate.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(gate, new FrameLayout.LayoutParams(-1, -1));
    }

    private void closeGate() {
        if (gate == null) return;
        root.removeView(gate);
        gate = null;
    }

    // ------------------------------------------------------------ hang

    private void sound(int res) {
        MediaPlayer m = MediaPlayer.create(ctx, res);
        if (m == null) return;
        m.setOnCompletionListener(MediaPlayer::release);
        m.start();
    }

    /** Futás közben halk, vidám zene; jó éjtnél nyugodt. */
    private void playMusic() {
        int res = Rutin.nema(ctx) ? 0 : night ? R.raw.zene_mese : Rutin.fut(ctx) ? R.raw.zene_feladat : 0;
        if (res == playerRes && player != null) return;
        stopMusic();
        if (res == 0) return;
        player = MediaPlayer.create(ctx, res);
        if (player == null) return;
        playerRes = res;
        player.setLooping(true);
        player.setVolume(0.25f, 0.25f);
        player.start();
    }

    private void stopMusic() {
        if (player != null) { player.release(); player = null; }
        playerRes = 0;
    }

    public void resume() { if (player != null) player.start(); updateTexts(); }

    public void pause() { if (player != null && player.isPlaying()) player.pause(); }

    /** Vissza gomb: a szülői zárat csukja be, ha nyitva van. */
    public boolean back() {
        if (gate == null) return false;
        closeGate();
        return true;
    }

    public void destroy() {
        h.removeCallbacksAndMessages(null);
        if (propAnim != null) propAnim.cancel();
        stopMusic();
    }
}
