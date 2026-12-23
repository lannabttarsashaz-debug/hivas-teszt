package hu.lanna.muse;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Kockakaland – olvasás nélkül játszható: nagy sárkány, képes gombok, a kockára bökve lehet dobni.
 * Játékok: 🎲 szabad dobás, ➕ összeadás (két kocka), 🍎 számolás csavarokkal, ⚔️ párbaj.
 * Magától nehezedik, ahogy egyre jobban megy. Legalul egy vékony sáv a ChatGPT-nek
 * (a képernyőmegosztáson látja, mi történik, és a kis sárkány hangján elmondja).
 * Nem Activity, hanem nézet: a lebegő ablakban és az appban is mehet.
 */
public class KockaJatek implements SensorEventListener {

    private static final int M_DOBAS = 0, M_OSSZEADAS = 1, M_SZAMOLAS = 2, M_PARBAJ = 3;
    private static final int TW_ETETES = 0, TW_CSALO = 1, TW_KOCKAVALASZTO = 2;
    private static final int TEAL_DARK = 0xFF145E57, CREAM = 0xFFFFF8E6;

    private final Context ctx;
    private final Runnable onBack;
    private final FrameLayout root;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final SharedPreferences prefs;
    private final float dp;

    private MuseView muse;
    private KockaView kocka;
    private AlmaTabla almak;
    private TextView chat, soundBtn;
    private LinearLayout choiceRow;
    private FrameLayout stage;
    private final TextView[] modeBtns = new TextView[4];

    private int mode = -1, twist;
    private boolean busy, soundOn;
    private int answer, target, crownsAnna, crownsDragon, partA;
    private boolean roundActive;   // számolásnál: egy kör folyik, most nem lehet újra dobni
    private boolean awaitingJudge; // csaló kis sárkány: Anna még nem döntött
    private int skillCount, skillAdd; // rejtett nehézség: ahogy jól megy, nő

    private SoundPool sp;
    private int sDobas, sPukk, sJo, sHoppa, sNyam, sSzint;
    private SensorManager sm;
    private long lastShake;

    public View getView() { return root; }

    public KockaJatek(Context c, Runnable backAction) {
        ctx = c;
        onBack = backAction;
        dp = ctx.getResources().getDisplayMetrics().density;
        prefs = ctx.getSharedPreferences("kocka", Context.MODE_PRIVATE);
        soundOn = prefs.getBoolean("sound", true);
        skillCount = prefs.getInt("skillCount", 0);
        skillAdd = prefs.getInt("skillAdd", 0);

        root = new FrameLayout(ctx);
        root.addView(new NappaliHatter(ctx), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // ---- színpad: nagy sárkány + kocka; a sarkokban két kicsi gomb
        stage = new FrameLayout(ctx);
        muse = new MuseView(ctx, false);
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        stage.addView(muse, new FrameLayout.LayoutParams(-1, -1));
        kocka = new KockaView(ctx);
        kocka.setOnClickListener(v -> onDie());
        stage.addView(kocka, new FrameLayout.LayoutParams(-1, -1));
        TextView back = circle("‹", 26);
        back.setOnClickListener(v -> onBack.run());
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(px(42), px(42), Gravity.TOP | Gravity.START);
        bl.leftMargin = bl.topMargin = px(12);
        stage.addView(back, bl);
        soundBtn = circle(soundOn ? "🔊" : "🔇", 17);
        soundBtn.setOnClickListener(v -> {
            soundOn = !soundOn;
            prefs.edit().putBoolean("sound", soundOn).apply();
            soundBtn.setText(soundOn ? "🔊" : "🔇");
        });
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(px(42), px(42), Gravity.TOP | Gravity.END);
        sl.rightMargin = sl.topMargin = px(12);
        stage.addView(soundBtn, sl);
        col.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        // ---- almák
        almak = new AlmaTabla(ctx);
        almak.setListener(new AlmaTabla.Listener() {
            @Override public void onCount(int k) { counted(k); }
            @Override public void onAllCounted(int n) { allCounted(n); }
            @Override public void onFeed(int k) { fed(k); }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, px(132));
        al.leftMargin = al.rightMargin = px(8);
        col.addView(almak, al);

        // ---- válaszgombok (csak ha kell)
        choiceRow = new LinearLayout(ctx);
        choiceRow.setGravity(Gravity.CENTER);
        choiceRow.setVisibility(View.GONE);
        col.addView(choiceRow, new LinearLayout.LayoutParams(-1, px(90)));

        // ---- játékválasztó: csak képek
        LinearLayout bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER);
        String[] icons = {"🎲", "➕", "🍎", "⚔️"};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            modeBtns[i] = new TextView(ctx);
            modeBtns[i].setText(icons[i]);
            modeBtns[i].setTextSize(i == 1 ? 30 : 28);
            modeBtns[i].setTextColor(TEAL_DARK);
            modeBtns[i].setTypeface(Typeface.DEFAULT_BOLD);
            modeBtns[i].setGravity(Gravity.CENTER);
            modeBtns[i].setOnClickListener(v -> setMode(k));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(66), px(62));
            lp.leftMargin = lp.rightMargin = px(7);
            bar.addView(modeBtns[i], lp);
        }
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, px(70));
        barLp.topMargin = px(4);
        col.addView(bar, barLp);

        // ---- sáv a ChatGPT-nek (diszkréten, legalul)
        chat = new TextView(ctx);
        chat.setTextSize(12);
        chat.setTextColor(0xEEFFFFFF);
        chat.setBackgroundColor(0x88204A46);
        chat.setPadding(px(10), px(4), px(10), px(6));
        chat.setMaxLines(2);
        chat.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = px(6);
        col.addView(chat, cl);

        loadSounds();
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        setMode(prefs.getInt("mode", M_DOBAS));
    }

    // ------------------------------------------------------------ segédek

    private int px(float d) { return (int) (d * dp); }

    private GradientDrawable round(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(px(radius));
        g.setStroke(px(2), stroke);
        return g;
    }

    private TextView circle(String s, int size) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(TEAL_DARK);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xAAFFF8E6);
        g.setStroke(px(1.5f), 0x99E9DDBF);
        t.setBackground(g);
        return t;
    }

    private TextView choice(String s, int size) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(size);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextColor(TEAL_DARK);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(CREAM, 0xFF5BC8B8, 22));
        t.setElevation(px(4));
        return t;
    }

    /** A ChatGPT-nek szóló sor: mi történik, és mit mond a kis sárkány. */
    private void say(String s) { chat.setText("🐉 " + s); }

    private void saveSkills() { prefs.edit().putInt("skillCount", skillCount).putInt("skillAdd", skillAdd).apply(); }

    private void loadSounds() {
        sp = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        sDobas = sp.load(ctx, R.raw.h_dobas, 1);
        sPukk = sp.load(ctx, R.raw.h_pukk, 1);
        sJo = sp.load(ctx, R.raw.h_jo, 1);
        sHoppa = sp.load(ctx, R.raw.h_hoppa, 1);
        sNyam = sp.load(ctx, R.raw.h_nyam, 1);
        sSzint = sp.load(ctx, R.raw.h_szint, 1);
    }

    private void play(int id, float vol) {
        if (soundOn && sp != null && id != 0) sp.play(id, vol, vol, 1, 0, 1f);
    }

    // ------------------------------------------------------------ játékválasztás

    private void setMode(int m) {
        mode = m;
        prefs.edit().putInt("mode", m).apply();
        busy = false;
        h.removeCallbacksAndMessages(null);
        for (int i = 0; i < 4; i++) {
            boolean on = i == m;
            modeBtns[i].setBackground(on ? round(0xFFBFEDE5, 0xFF5BC8B8, 22) : round(0x99FFF8E6, 0x66E9DDBF, 22));
            modeBtns[i].setScaleX(on ? 1.08f : 1f);
            modeBtns[i].setScaleY(on ? 1.08f : 1f);
        }
        almak.clear();
        hideChoices();
        kocka.setVisibility(View.VISIBLE);
        kocka.setHighlight(-1);
        kocka.setLabels(null);
        muse.cheer(true);
        switch (m) {
            case M_DOBAS:
                setDice(1);
                say("Játék: szabad dobás. Anna a kockára bökve dob, a kis sárkány megszámolja az almákat.");
                invite();
                break;
            case M_OSSZEADAS:
                setDice(2);
                say("Játék: összeadás két kockával. Anna a kockára bökve dob, aztán megszámolja az összes almát.");
                invite();
                break;
            case M_SZAMOLAS:
                setDice(1);
                say("Játék: számolás meglepetésekkel.");
                nextCountRound();
                break;
            default:
                crownsAnna = 0; crownsDragon = 0;
                setDice(2);
                duelLabels();
                say("Játék: párbaj. Anna (bal kocka, 👧) és a kis sárkány (jobb kocka, 🐉) dob, a nagyobb nyer.");
                invite();
                break;
        }
    }

    /** 1 kockánál a kocka a sárkány mellett áll, 2-nél a két oldalán. */
    private void setDice(int n) {
        kocka.setCount(n);
        // a sárkány nagy és kicsit feljebb áll, a kocka a lábánál
        int sh = stage.getHeight() > 0 ? stage.getHeight() : (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.55f);
        muse.setTranslationY(-sh * 0.07f);
        if (n == 1) { kocka.setPlacement(0.8f, false, 0.8f, 0.34f); muse.setTranslationX(-stageWidth() * 0.1f); }
        else { kocka.setPlacement(0.5f, true, 0.82f, 0.28f); muse.setTranslationX(0); }
    }

    private int stageWidth() { return stage.getWidth() > 0 ? stage.getWidth() : ctx.getResources().getDisplayMetrics().widthPixels; }

    private void invite() { kocka.setInviting(true); }

    // ------------------------------------------------------------ dobás

    private void onDie() {
        if (busy || kocka.isRolling()) return;
        if (choiceRow.getVisibility() == View.VISIBLE) return; // előbb válaszolni kell
        if (mode == M_SZAMOLAS && (twist == TW_KOCKAVALASZTO || roundActive)) return;
        busy = true;
        hideChoices();
        almak.clear();
        kocka.setHighlight(-1);
        muse.doAction(MuseView.A_THROW);
        play(sDobas, 1f);
        int[] forced = null;
        if (mode == M_OSSZEADAS) {
            int max = Math.min(6, 2 + skillAdd / 2);
            forced = new int[]{1 + rnd.nextInt(max), 1 + rnd.nextInt(max)};
        } else if (mode == M_SZAMOLAS) {
            forced = new int[]{1 + rnd.nextInt(countMax())};
        }
        kocka.roll(this::rolled, forced);
    }

    private int countMax() { return Math.min(6, 3 + skillCount / 2); }

    private void rolled(int[] v) {
        switch (mode) {
            case M_DOBAS:
                say("Anna dobott: " + v[0] + ". A kis sárkány megszámolja az almákat.");
                almak.setApples(v[0], AlmaTabla.AUTO);
                break;
            case M_OSSZEADAS:
                answer = v[0] + v[1];
                partA = v[0];
                if (skillAdd >= 5 && rnd.nextBoolean()) { // fejben számolás, három szám közül
                    almak.setGroups(v[0], v[1], "+", false);
                    say("Összeadás: " + v[0] + " + " + v[1] + " = ? Anna kiválasztja a jó számot.");
                    muse.doAction(MuseView.A_THINK);
                    showNumberChoices(answer, 2, 12);
                    busy = false;
                } else {
                    almak.setGroups(v[0], v[1], "+", true);
                    say("Összeadás: " + v[0] + " + " + v[1] + " = ? Anna egyenként megböki és megszámolja az összes almát.");
                    muse.doAction(MuseView.A_THINK);
                }
                break;
            case M_SZAMOLAS:
                target = v[0];
                roundActive = true;
                if (twist == TW_ETETES) {
                    int extra = 1 + rnd.nextInt(3);
                    almak.setApples(Math.min(12, target + extra), AlmaTabla.FEED);
                    say("Etetés: a kis sárkány éhes, " + target + " almát kér (annyit, amennyi a kockán van). Anna megböki az almákat, és a kis sárkány megeszi őket.");
                    muse.cheer(true);
                    busy = false;
                } else { // csaló kis sárkány: néha elszámolja
                    almak.setApples(target, AlmaTabla.QUIET);
                    boolean mistake = rnd.nextInt(3) != 0;
                    int[] labels = new int[target];
                    for (int i = 0; i < target; i++) labels[i] = i + 1;
                    if (mistake) {
                        if (target >= 3 && rnd.nextBoolean()) { // kihagy egy számot
                            int skip = 1 + rnd.nextInt(target - 1);
                            for (int i = skip; i < target; i++) labels[i] = i + 2;
                        } else if (target >= 2) { // kétszer mond egy számot
                            int rep = 1 + rnd.nextInt(target - 1);
                            for (int i = rep; i < target; i++) labels[i] = i;
                        } else labels[0] = 2;
                    }
                    answer = labels[target - 1]; // ennyit mond a kis sárkány
                    awaitingJudge = true;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < target; i++) sb.append(i > 0 ? ", " : "").append(labels[i]);
                    say("A kis sárkány számol: " + sb + ". Szerinte " + answer + " alma. Igaz? (Valójában " + target + ".) Anna 👍 vagy 👎 gombbal válaszol.");
                    muse.doAction(MuseView.A_NOD);
                    almak.dragonCounts(labels);
                }
                break;
            default:
                duel(v[0], v[1]);
        }
    }

    private void counted(int k) {
        play(sPukk, 0.7f);
        muse.doAction(MuseView.A_NOD);
    }

    private void allCounted(int n) {
        if (mode == M_DOBAS) {
            almak.showDigit(n);
            say(n + "! Ennyi alma van. Anna újra dobhat.");
            muse.doAction(n == 6 ? MuseView.A_STARS : rnd.nextBoolean() ? MuseView.A_HEARTS : MuseView.A_JUMP);
            play(sJo, 0.6f);
            busy = false;
            invite();
        } else if (mode == M_OSSZEADAS) {
            almak.showDigit(n);
            success("Megszámolta: összesen " + n + " alma! Ügyes!");
            skillAdd = Math.min(12, skillAdd + 1);
            saveSkills();
            h.postDelayed(() -> { busy = false; hideChoices(); invite(); }, 1800);
        } else if (mode == M_SZAMOLAS && twist == TW_CSALO) {
            if (awaitingJudge) h.postDelayed(this::showThumbs, 400);
        } else if (mode == M_SZAMOLAS && twist == TW_KOCKAVALASZTO) {
            almak.showDigit(n);
        }
    }

    private void fed(int k) {
        muse.eat();
        play(sNyam, 0.9f);
        if (k == target) {
            almak.setApples(0, AlmaTabla.QUIET); // a maradék elbújik
            h.postDelayed(() -> {
                almak.showDigit(target);
                success("Pont " + target + " almát evett meg! Tele a pocakja!");
                skillCount = Math.min(12, skillCount + 1);
                saveSkills();
                h.postDelayed(this::nextCountRound, 2600);
            }, 900);
        } else {
            say("Nyam-nyam! Megevett " + k + " almát, még " + (target - k) + " kell.");
        }
    }

    private void duelLabels() {
        StringBuilder a = new StringBuilder("👧"), d = new StringBuilder("🐉");
        for (int i = 0; i < crownsAnna; i++) a.append("👑");
        for (int i = 0; i < crownsDragon; i++) d.append("👑");
        kocka.setLabels(new String[]{a.toString(), d.toString()});
    }

    private void duel(int a, int b) {
        almak.setGroups(a, b, a > b ? ">" : a < b ? "<" : "=", false);
        if (a > b) {
            crownsAnna++;
            kocka.setHighlight(0);
            say("Párbaj: Anna " + a + ", kis sárkány " + b + ". Anna nyert! A kis sárkány gratulál.");
            muse.doAction(MuseView.A_HEARTS);
            play(sJo, 0.8f);
        } else if (b > a) {
            crownsDragon++;
            kocka.setHighlight(1);
            say("Párbaj: Anna " + a + ", kis sárkány " + b + ". Most a kis sárkány nyert! Hihi!");
            muse.doAction(MuseView.A_CHEER);
            play(sPukk, 0.8f);
        } else {
            say("Párbaj: mindketten " + a + "-t dobtak. Döntetlen!");
            muse.doAction(MuseView.A_STARS);
            play(sJo, 0.6f);
        }
        if (crownsAnna >= 5 || crownsDragon >= 5) { // nagy ünneplés, aztán újra
            boolean annaWon = crownsAnna >= 5;
            h.postDelayed(() -> {
                play(sSzint, 1f);
                muse.doAction(MuseView.A_RAINBOW);
                say(annaWon ? "Anna megszerezte az ötödik koronát! Ő a párbaj királynője!" : "A kis sárkánynak lett öt koronája! Kezdjük újra?");
                crownsAnna = 0; crownsDragon = 0;
                duelLabels();
            }, 1600);
        }
        duelLabels();
        busy = false;
        invite();
    }

    // ------------------------------------------------------------ számolás csavarokkal

    private void nextCountRound() {
        if (mode != M_SZAMOLAS) return;
        hideChoices();
        almak.clear();
        kocka.setVisibility(View.VISIBLE);
        busy = false;
        roundActive = false;
        awaitingJudge = false;
        // a csavarok fokozatosan jönnek be
        int kinds = skillCount < 1 ? 1 : skillCount < 3 ? 2 : 3;
        int t;
        do { t = rnd.nextInt(kinds); } while (kinds > 1 && t == twist && rnd.nextBoolean());
        twist = t;
        if (twist == TW_KOCKAVALASZTO) {
            target = 1 + rnd.nextInt(countMax());
            answer = target;
            kocka.show(target);
            kocka.setVisibility(View.INVISIBLE); // különben elárulná
            kocka.setInviting(false);
            almak.setApples(target, AlmaTabla.TAP);
            say("Melyik kocka? Anna megszámolja az almákat (bökéssel), aztán kiválasztja azt a kockát, amelyiken ugyanennyi pötty van. (" + target + " alma)");
            muse.doAction(MuseView.A_THINK);
            showDiceChoices(target);
        } else {
            say(twist == TW_ETETES ? "Etetés jön: Anna a kockára bökve dob, annyi almát kér a kis sárkány."
                    : "Jön a csaló kis sárkány: Anna dob, a kis sárkány megszámolja, de néha téved. Anna kijavítja.");
            invite();
        }
    }

    private void showThumbs() {
        showChoiceRow();
        addChoice(choice("👍", 34), 112, () -> judge(true));
        addChoice(choice("👎", 34), 112, () -> judge(false));
    }

    private void judge(boolean saysRight) {
        if (!awaitingJudge) return;
        awaitingJudge = false;
        boolean dragonRight = answer == target;
        if (saysRight == dragonRight) {
            hideChoices();
            if (!dragonRight) almak.recountCorrectly();
            h.postDelayed(() -> almak.showDigit(target), dragonRight ? 0 : target * 560L + 400);
            success(dragonRight ? "Igen, tényleg " + target + "! Jól számolt a kis sárkány."
                    : "Igaza van Annának, a kis sárkány tévedett! Valójában " + target + ". Köszöni, hogy kijavította!");
            skillCount = Math.min(12, skillCount + 1);
            saveSkills();
            h.postDelayed(this::nextCountRound, dragonRight ? 2600 : target * 560L + 3200);
        } else {
            hideChoices();
            wrong(dragonRight ? "Hoppá! Pedig most jól számolt. Számoljuk meg együtt!" : "Hoppá! Tévedett a kis sárkány. Számoljuk meg együtt újra!");
            almak.recountCorrectly();
            h.postDelayed(() -> almak.showDigit(target), target * 560L + 400);
            h.postDelayed(this::nextCountRound, target * 560L + 3200);
        }
    }

    // ------------------------------------------------------------ válaszgombok

    private void hideChoices() {
        choiceRow.removeAllViews();
        choiceRow.setVisibility(View.GONE);
    }

    private void showChoiceRow() {
        choiceRow.removeAllViews();
        choiceRow.setVisibility(View.VISIBLE);
        kocka.setInviting(false);
    }

    private void addChoice(View v, int widthDp, Runnable onClick) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(widthDp), px(80));
        lp.leftMargin = lp.rightMargin = px(8);
        v.setOnClickListener(x -> {
            x.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80)
                    .withEndAction(() -> x.animate().scaleX(1).scaleY(1).setDuration(120).start()).start();
            onClick.run();
        });
        choiceRow.addView(v, lp);
    }

    private void showNumberChoices(int right, int min, int max) {
        List<Integer> opts = new ArrayList<>();
        opts.add(right);
        while (opts.size() < 3) {
            int o = right + (rnd.nextInt(5) - 2);
            if (o >= min && o <= max && !opts.contains(o)) opts.add(o);
        }
        Collections.shuffle(opts, rnd);
        showChoiceRow();
        for (int o : opts) addChoice(choice(String.valueOf(o), 32), 88, () -> answerAdd(o));
    }

    private void answerAdd(int n) {
        if (n == answer) {
            hideChoices();
            almak.showDigit(answer);
            success("Igen, " + answer + "! Fejben is ki tudta számolni!");
            skillAdd = Math.min(12, skillAdd + 1);
            saveSkills();
            h.postDelayed(() -> { busy = false; invite(); }, 1800);
        } else {
            wrong("Hoppá! Számoljuk meg együtt az almákat!");
            hideChoices();
            skillAdd = Math.max(0, skillAdd - 1);
            saveSkills();
            busy = true;
            // most bökéssel számolja meg (a két csoport marad)
            h.postDelayed(() -> almak.setGroups(partA, answer - partA, "+", true), 600);
        }
    }

    private void showDiceChoices(int right) {
        List<Integer> opts = new ArrayList<>();
        opts.add(right);
        while (opts.size() < 3) { int o = 1 + rnd.nextInt(6); if (!opts.contains(o)) opts.add(o); }
        Collections.shuffle(opts, rnd);
        showChoiceRow();
        for (int o : opts) {
            KockaView mini = new KockaView(ctx);
            mini.show(o);
            addChoice(mini, 88, () -> pickDie(o));
        }
    }

    private void pickDie(int o) {
        if (o == answer) {
            hideChoices();
            kocka.show(answer);
            kocka.setVisibility(View.VISIBLE);
            almak.showDigit(answer);
            success("Igen! Ezen a kockán is " + answer + " pötty van!");
            skillCount = Math.min(12, skillCount + 1);
            saveSkills();
            h.postDelayed(this::nextCountRound, 2800);
        } else {
            wrong("Hoppá! Az a kocka " + o + " pöttyös. Számoljuk meg az almákat együtt!");
            almak.recountCorrectly();
            skillCount = Math.max(0, skillCount - 1);
            saveSkills();
        }
    }

    private void success(String text) {
        play(sJo, 0.9f);
        say(text);
        if (rnd.nextInt(7) == 0) { muse.doAction(MuseView.A_RAINBOW); play(sSzint, 0.8f); } // titkos meglepetés
        else muse.doAction(MuseView.A_CHEER);
    }

    private void wrong(String text) {
        play(sHoppa, 0.8f);
        muse.doAction(MuseView.A_OOPS);
        say(text);
    }

    // ------------------------------------------------------------ rázás = dobás

    @Override
    public void onSensorChanged(SensorEvent e) {
        float g = (float) Math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH;
        long now = SystemClock.uptimeMillis();
        if (g > 2.3f && now - lastShake > 1500) {
            lastShake = now;
            onDie();
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    /** Vissza gomb: nincs mit bezárni. */
    public boolean back() { return false; }

    /** A játék láthatóvá vált: rázásfigyelés be, kocka a helyére. */
    public void resume() {
        Sensor acc = sm != null ? sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
        if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
        stage.post(() -> setDice(kocka.getCount()));
    }

    public void pause() {
        if (sm != null) sm.unregisterListener(this);
    }

    public void destroy() {
        pause();
        h.removeCallbacksAndMessages(null);
        if (sp != null) { sp.release(); sp = null; }
    }
}
