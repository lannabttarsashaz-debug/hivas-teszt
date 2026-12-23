package hu.lanna.muse;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Kockakaland: a kis sárkány dobókockás számolós játéka.
 * Fülek: Dobás (1 kocka / 2 kocka / párbaj), Számolás (almák megszámolása), Kihívás (5 szint).
 */
public class KockaActivity extends Activity implements SensorEventListener {

    private static final String[] W = {"nulla", "egy", "kettő", "három", "négy", "öt", "hat", "hét", "nyolc", "kilenc", "tíz", "tizenegy", "tizenkettő"};
    private static final String[] ACC = {"nullát", "egyet", "kettőt", "hármat", "négyet", "ötöt", "hatot", "hetet", "nyolcat", "kilencet", "tizet", "tizenegyet", "tizenkettőt"};
    private static final String[] PRAISE = {"Ügyes vagy!", "Szuper!", "Hű, de okos vagy!", "Hibátlan!", "Ez az, kapitány!", "Bravó!", "Pontosan!"};
    private static final String[] LEVELS = {"Számolás", "Melyik szám?", "Adj almát!", "Ki dobott nagyobbat?", "Összeadás"};

    private static final int M_DOBAS = 0, M_SZAMOLAS = 1, M_KIHIVAS = 2;
    private static final int TEAL = 0xFF1C7D74, TEAL_DARK = 0xFF145E57, CREAM = 0xFFFFF8E6, GOLD = 0xFFF2B630;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private SharedPreferences prefs;
    private float dp;

    private MuseView muse;
    private KockaView kocka;
    private AlmaTabla almak;
    private TextView bubble, rollBtn, appleBtn, soundBtn, levelText;
    private LinearLayout segRow, choiceRow;
    private final TextView[] tabs = new TextView[3];
    private final TextView[] segs = new TextView[3];
    private FrameLayout stage, panel;

    private int mode = M_DOBAS, diceCount = 1;
    private boolean parbaj, busy;
    private int scoreAnna, scoreSarkany;
    private int apples, applesEver, level, progress, skin, pip;
    private boolean soundOn;

    // kihívás állapota
    private int answer;           // a helyes válasz
    private boolean answered;     // ezt a feladatot már megoldotta
    private boolean mistakeTask;  // a kis sárkány „téved” feladat
    private int dragonGuess;

    // hangok
    private SoundPool sp;
    private int sDobas, sPukk, sJo, sHoppa, sNyam, sSzint;

    // rázás
    private SensorManager sm;
    private long lastShake;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dp = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences("kocka", MODE_PRIVATE);
        apples = prefs.getInt("apples", 0);
        applesEver = prefs.getInt("applesEver", 0);
        level = prefs.getInt("level", 1);
        progress = prefs.getInt("progress", 0);
        skin = prefs.getInt("skin", 0);
        pip = prefs.getInt("pip", 0);
        soundOn = prefs.getBoolean("sound", true);
        diceCount = prefs.getInt("dice", 1);

        FrameLayout root = new FrameLayout(this);
        root.addView(new NappaliHatter(this), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // ---- felső sáv
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(12), px(14), px(12), px(4));
        TextView back = circle("‹", 30);
        back.setOnClickListener(v -> finish());
        top.addView(back, new LinearLayout.LayoutParams(px(48), px(48)));
        TextView title = new TextView(this);
        title.setText("Kockakaland");
        title.setTextSize(24);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        title.setTextColor(TEAL_DARK);
        title.setGravity(Gravity.CENTER);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        appleBtn = pill("🍎 0");
        appleBtn.setOnClickListener(v -> feed());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, px(44));
        alp.rightMargin = px(6);
        top.addView(appleBtn, alp);
        TextView skinBtn = circle("🎨", 20);
        skinBtn.setOnClickListener(v -> openPanel());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(px(44), px(44));
        slp.rightMargin = px(6);
        top.addView(skinBtn, slp);
        soundBtn = circle(soundOn ? "🔊" : "🔇", 20);
        soundBtn.setOnClickListener(v -> {
            soundOn = !soundOn;
            prefs.edit().putBoolean("sound", soundOn).apply();
            soundBtn.setText(soundOn ? "🔊" : "🔇");
        });
        top.addView(soundBtn, new LinearLayout.LayoutParams(px(44), px(44)));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // ---- 1 kocka / 2 kocka / párbaj, illetve a kihívás szintje
        FrameLayout segWrap = new FrameLayout(this);
        segRow = new LinearLayout(this);
        segRow.setPadding(px(4), px(4), px(4), px(4));
        segRow.setBackground(round(0xEEFFF8E6, 0xFFE9DDBF, 24));
        String[] segNames = {"1 kocka", "2 kocka", "Párbaj"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            segs[i] = new TextView(this);
            segs[i].setText(segNames[i]);
            segs[i].setTextSize(17);
            segs[i].setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            segs[i].setGravity(Gravity.CENTER);
            segs[i].setPadding(px(16), 0, px(16), 0);
            segs[i].setOnClickListener(v -> chooseSeg(k));
            segRow.addView(segs[i], new LinearLayout.LayoutParams(-2, px(40)));
        }
        segWrap.addView(segRow, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        levelText = new TextView(this);
        levelText.setTextSize(18);
        levelText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        levelText.setTextColor(TEAL_DARK);
        levelText.setGravity(Gravity.CENTER);
        levelText.setPadding(px(18), 0, px(18), 0);
        levelText.setBackground(round(0xEEFFF8E6, 0xFFE9DDBF, 24));
        levelText.setOnClickListener(v -> { // anya válthat szintet
            level = level % 5 + 1; progress = 0; saveProgress(); setMode(M_KIHIVAS);
        });
        segWrap.addView(levelText, new FrameLayout.LayoutParams(-2, px(48), Gravity.CENTER));
        col.addView(segWrap, new LinearLayout.LayoutParams(-1, px(56)));

        // ---- színpad: sárkány + kocka
        stage = new FrameLayout(this);
        muse = new MuseView(this, false);
        muse.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && muse.hitsDragon(e.getX(), e.getY())) muse.tap();
            return true;
        });
        stage.addView(muse, new FrameLayout.LayoutParams(-1, -1));
        kocka = new KockaView(this);
        kocka.setSkin(skin);
        kocka.setPip(pip);
        kocka.setOnClickListener(v -> onMainButton());
        stage.addView(kocka, new FrameLayout.LayoutParams(-1, -1));
        col.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        // ---- szövegbuborék
        bubble = new TextView(this);
        bubble.setTextSize(19);
        bubble.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        bubble.setTextColor(TEAL_DARK);
        bubble.setGravity(Gravity.CENTER);
        bubble.setPadding(px(18), px(10), px(18), px(10));
        bubble.setMinHeight(px(58));
        bubble.setBackground(round(0xF5FFF8E6, 0xFFE9DDBF, 26));
        bubble.setElevation(px(3));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.leftMargin = bl.rightMargin = px(16);
        col.addView(bubble, bl);

        // ---- almák
        almak = new AlmaTabla(this);
        almak.setListener(new AlmaTabla.Listener() {
            @Override public void onCount(int k) { counted(k); }
            @Override public void onAllCounted(int n) { allCounted(n); }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, px(124));
        al.leftMargin = al.rightMargin = px(10);
        al.topMargin = px(6);
        col.addView(almak, al);

        // ---- nagy gomb vagy válaszgombok
        FrameLayout action = new FrameLayout(this);
        rollBtn = new TextView(this);
        rollBtn.setTextSize(28);
        rollBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rollBtn.setTextColor(0xFF6B3A06);
        rollBtn.setGravity(Gravity.CENTER);
        GradientDrawable yb = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFFFD668, 0xFFF2A82A});
        yb.setCornerRadius(px(40));
        yb.setStroke(px(2), 0xFFFFE9A8);
        rollBtn.setBackground(yb);
        rollBtn.setElevation(px(6));
        rollBtn.setOnClickListener(v -> onMainButton());
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(-1, px(74), Gravity.CENTER);
        rl.leftMargin = rl.rightMargin = px(30);
        action.addView(rollBtn, rl);
        choiceRow = new LinearLayout(this);
        choiceRow.setGravity(Gravity.CENTER);
        choiceRow.setVisibility(View.GONE);
        action.addView(choiceRow, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams acl = new LinearLayout.LayoutParams(-1, px(92));
        acl.topMargin = px(4);
        col.addView(action, acl);

        // ---- fülek
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setPadding(px(6), px(6), px(6), px(6));
        tabBar.setBackground(round(0xF2FFF8E6, 0xFFE9DDBF, 30));
        String[] tn = {"🎲\nDobás", "🍎\nSzámolás", "🏆\nKihívás"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            tabs[i] = new TextView(this);
            tabs[i].setText(tn[i]);
            tabs[i].setTextSize(15);
            tabs[i].setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setTextColor(TEAL_DARK);
            tabs[i].setOnClickListener(v -> setMode(k));
            tabBar.addView(tabs[i], new LinearLayout.LayoutParams(0, -1, 1));
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, px(74));
        tl.leftMargin = tl.rightMargin = px(14);
        tl.topMargin = px(4);
        tl.bottomMargin = px(14);
        col.addView(tabBar, tl);

        setContentView(root);
        loadSounds();
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        updateApples();
        setMode(M_DOBAS);
    }

    // ------------------------------------------------------------ segédek a kinézethez

    private int px(float d) { return (int) (d * dp); }

    private GradientDrawable round(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(px(radius));
        g.setStroke(px(2), stroke);
        return g;
    }

    private TextView circle(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(TEAL_DARK);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xF2FFF8E6);
        g.setStroke(px(2), 0xFFE9DDBF);
        t.setBackground(g);
        t.setElevation(px(3));
        return t;
    }

    private TextView pill(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextColor(0xFFB3261E);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(12), 0, px(12), 0);
        t.setBackground(round(0xF2FFF8E6, 0xFFE9DDBF, 22));
        t.setElevation(px(3));
        return t;
    }

    private TextView choice(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(30);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextColor(TEAL_DARK);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(CREAM, 0xFF5BC8B8, 22));
        t.setElevation(px(4));
        return t;
    }

    private void say(String s) {
        bubble.setText(s);
        bubble.setScaleX(0.94f);
        bubble.setScaleY(0.94f);
        bubble.animate().scaleX(1).scaleY(1).setDuration(180).start();
    }

    private String cap(String s) { return s.substring(0, 1).toUpperCase() + s.substring(1); }

    // ------------------------------------------------------------ hangok

    private void loadSounds() {
        sp = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        sDobas = sp.load(this, R.raw.h_dobas, 1);
        sPukk = sp.load(this, R.raw.h_pukk, 1);
        sJo = sp.load(this, R.raw.h_jo, 1);
        sHoppa = sp.load(this, R.raw.h_hoppa, 1);
        sNyam = sp.load(this, R.raw.h_nyam, 1);
        sSzint = sp.load(this, R.raw.h_szint, 1);
    }

    private void play(int id, float vol) {
        if (soundOn && sp != null && id != 0) sp.play(id, vol, vol, 1, 0, 1f);
    }

    // ------------------------------------------------------------ almák, etetés

    private void updateApples() { appleBtn.setText("🍎 " + apples); }

    private void addApple(int n) {
        apples += n;
        applesEver += n;
        prefs.edit().putInt("apples", apples).putInt("applesEver", applesEver).apply();
        updateApples();
        appleBtn.animate().scaleX(1.25f).scaleY(1.25f).setDuration(160)
                .withEndAction(() -> appleBtn.animate().scaleX(1).scaleY(1).setDuration(200).start()).start();
        for (int i = 1; i < KockaView.SKIN_NEED.length; i++) {
            int need = KockaView.SKIN_NEED[i];
            if (applesEver - n < need && applesEver >= need) {
                final String name = KockaView.SKIN_NAMES[i];
                h.postDelayed(() -> { say("Új kockát kaptál: " + name + "kocka! Nézd meg a 🎨 gombnál!"); muse.doAction(MuseView.A_RAINBOW); }, 2600);
            }
        }
    }

    private void feed() {
        if (apples <= 0) { say("Elfogytak az almák. Szerezzünk újakat!"); muse.doAction(MuseView.A_THINK); return; }
        apples--;
        prefs.edit().putInt("apples", apples).apply();
        updateApples();
        muse.eat();
        play(sNyam, 0.9f);
        String[] t = {"Nyam-nyam! Köszönöm!", "Hű, de finom alma!", "Mmm, ropogós! Köszi!", "Nyamm! Ettől leszek erős!"};
        say(t[rnd.nextInt(t.length)]);
    }

    // ------------------------------------------------------------ módok

    private void setMode(int m) {
        mode = m;
        busy = false;
        h.removeCallbacksAndMessages(null);
        for (int i = 0; i < 3; i++) {
            boolean on = i == m;
            tabs[i].setBackground(on ? round(0xFFBFEDE5, 0xFF8FD8CB, 24) : null);
            tabs[i].setTextColor(on ? TEAL_DARK : 0xFF4E8F88);
        }
        almak.clear();
        hideChoices();
        kocka.setLabels(null);
        kocka.setHighlight(-1);
        kocka.setVisibility(View.VISIBLE);
        if (m == M_KIHIVAS) {
            segRow.setVisibility(View.GONE);
            levelText.setVisibility(View.VISIBLE);
            showLevel();
            answered = true;
            rollBtn.setText("✨ Új feladat!");
            setDice(1);
            say("Kihívás! " + level + ". szint: " + LEVELS[level - 1] + ". Nyomd meg a gombot!");
            muse.cheer(true);
        } else {
            segRow.setVisibility(View.VISIBLE);
            levelText.setVisibility(View.GONE);
            segs[2].setVisibility(m == M_DOBAS ? View.VISIBLE : View.GONE);
            if (m != M_DOBAS) parbaj = false;
            refreshSegs();
            rollBtn.setText("🎲  Dobjunk!");
            if (m == M_DOBAS) say(parbaj ? "Párbaj! Ki dob nagyobbat, te vagy én?" : "Dobjunk! Nyomd meg a gombot, vagy rázd meg a telefont!");
            else say("Dobj, aztán számoljuk meg együtt az almákat!");
            muse.cheer(true);
        }
    }

    private void chooseSeg(int k) {
        if (busy) return;
        if (k == 2) { parbaj = true; scoreAnna = 0; scoreSarkany = 0; }
        else { parbaj = false; diceCount = k + 1; prefs.edit().putInt("dice", diceCount).apply(); }
        refreshSegs();
        almak.clear();
        kocka.setHighlight(-1);
        say(parbaj ? "Párbaj! Te dobsz az egyik kockával, én a másikkal. Kié lesz a nagyobb?"
                : diceCount == 1 ? "Egy kockával dobunk." : "Két kockával dobunk! Az sok alma lesz!");
    }

    private void refreshSegs() {
        int active = parbaj ? 2 : diceCount - 1;
        for (int i = 0; i < 3; i++) {
            boolean on = i == active;
            segs[i].setBackground(on ? round(0xFFFFD668, 0xFFF2A82A, 20) : null);
            segs[i].setTextColor(on ? 0xFF6B3A06 : TEAL_DARK);
        }
        if (parbaj) { setDice(2); kocka.setLabels(new String[]{"Anna", "Kis sárkány"}); }
        else { setDice(diceCount); kocka.setLabels(null); }
    }

    /** 1 kockánál a kocka a sárkány mellett áll, 2-nél a két oldalán. */
    private void setDice(int n) {
        kocka.setCount(n);
        if (n == 1) { kocka.setPlacement(0.8f, false); muse.setTranslationX(-stageWidth() * 0.13f); }
        else { kocka.setPlacement(0.5f, true); muse.setTranslationX(0); }
    }

    private int stageWidth() { return stage.getWidth() > 0 ? stage.getWidth() : getResources().getDisplayMetrics().widthPixels; }

    private void showLevel() {
        StringBuilder st = new StringBuilder();
        for (int i = 0; i < 5; i++) st.append(i < progress ? "⭐" : "☆");
        levelText.setText(level + ". szint  " + st);
    }

    private void saveProgress() { prefs.edit().putInt("level", level).putInt("progress", progress).apply(); }

    // ------------------------------------------------------------ a nagy gomb

    private void onMainButton() {
        if (busy || kocka.isRolling()) return;
        if (mode == M_KIHIVAS) { newTask(); return; }
        roll();
    }

    private void roll() {
        busy = true;
        almak.clear();
        hideChoices();
        kocka.setHighlight(-1);
        muse.doAction(MuseView.A_THROW);
        play(sDobas, 1f);
        say(rnd.nextBoolean() ? "Gurul a kocka…" : "Hopp, dobom!");
        kocka.roll(this::rolled);
    }

    private void rolled(int[] v) {
        if (mode == M_DOBAS && parbaj) { duel(v[0], v[1]); return; }
        int sum = v[0] + (kocka.getCount() == 2 ? v[1] : 0);
        if (mode == M_DOBAS) {
            if (kocka.getCount() == 2) say(cap(ACC[v[0]]) + " és " + ACC[v[1]] + " dobtunk! Számoljuk össze!");
            else say(cap(ACC[sum]) + " dobtunk!");
            almak.setApples(sum, AlmaTabla.AUTO);
        } else {
            muse.doAction(MuseView.A_THINK);
            say("Számoljuk meg együtt! Bökd meg az almákat egyenként!");
            almak.setApples(sum, AlmaTabla.TAP);
        }
    }

    private void counted(int k) {
        play(sPukk, 0.7f);
        muse.doAction(MuseView.A_NOD);
        if (mode != M_KIHIVAS || level == 3) say(cap(W[k]) + "!");
    }

    private void allCounted(int n) {
        almak.showDigit(n);
        if (mode == M_KIHIVAS) return; // a kihívásban a válaszgombok döntenek
        h.postDelayed(() -> {
            if (mode == M_DOBAS) {
                boolean special = n == 6 || n == 12 || (kocka.getCount() == 2 && n >= 10);
                say(cap(W[n]) + (special ? "! Hű, de sok! Ez nagy dobás volt!" : "! Ennyi almánk van."));
                muse.doAction(special ? MuseView.A_STARS : MuseView.A_HEARTS);
                play(sJo, 0.6f);
            } else {
                say("Ez " + W[n] + "! " + PRAISE[rnd.nextInt(PRAISE.length)] + " Kapsz egy almát! 🍎");
                muse.doAction(MuseView.A_CHEER);
                play(sJo, 0.8f);
                addApple(1);
            }
            busy = false;
        }, 450);
    }

    private void duel(int a, int b) {
        almak.setGroups(a, b, new String[]{"Anna", "Kis sárkány", a > b ? ">" : a < b ? "<" : "="});
        if (a > b) {
            scoreAnna++;
            kocka.setHighlight(0);
            say("Anna nyert! Te dobtál nagyobbat! (" + scoreAnna + " : " + scoreSarkany + ")");
            muse.doAction(MuseView.A_HEARTS);
            play(sJo, 0.8f);
        } else if (b > a) {
            scoreSarkany++;
            kocka.setHighlight(1);
            say("Most én nyertem! Hihi! (" + scoreAnna + " : " + scoreSarkany + ")");
            muse.doAction(MuseView.A_CHEER);
            play(sPukk, 0.8f);
        } else {
            say("Egyforma! Döntetlen! (" + scoreAnna + " : " + scoreSarkany + ")");
            muse.doAction(MuseView.A_STARS);
            play(sJo, 0.6f);
        }
        busy = false;
    }

    // ------------------------------------------------------------ kihívás

    private void newTask() {
        almak.clear();
        hideChoices();
        kocka.setLabels(null);
        kocka.setHighlight(-1);
        answered = false;
        mistakeTask = false;
        kocka.setVisibility(View.VISIBLE);
        switch (level) {
            case 1: { // megszámolja az almákat
                setDice(1);
                busy = true;
                muse.doAction(MuseView.A_THROW);
                play(sDobas, 1f);
                kocka.roll(v -> {
                    answer = v[0];
                    almak.setApples(answer, AlmaTabla.TAP);
                    if (rnd.nextInt(4) == 0) { // a kis sárkány „téved”
                        mistakeTask = true;
                        dragonGuess = rnd.nextBoolean() ? answer : Math.max(1, Math.min(6, answer + (rnd.nextBoolean() ? 1 : -1)));
                        if (dragonGuess == answer && rnd.nextBoolean()) dragonGuess = answer == 6 ? 5 : answer + 1;
                        say("Szerintem ez " + W[dragonGuess] + " alma. Igazam van?");
                        muse.doAction(MuseView.A_THINK);
                        showYesNo();
                    } else {
                        say("Hány almánk van? Számold meg, aztán válassz!");
                        muse.doAction(MuseView.A_THINK);
                        showNumberChoices(answer, 1, 6);
                    }
                    busy = false;
                }, null);
                break;
            }
            case 2: { // melyik kockán van ennyi pötty?
                setDice(1);
                answer = 1 + rnd.nextInt(6);
                kocka.show(answer);
                kocka.setVisibility(View.INVISIBLE); // különben elárulná a választ
                almak.showDigit(answer);
                say("Ez a szám: " + W[answer] + ". Melyik kockán van ennyi pötty?");
                muse.doAction(MuseView.A_THINK);
                showDiceChoices(answer);
                break;
            }
            case 3: { // adj nekem X almát
                setDice(1);
                answer = 2 + rnd.nextInt(5);
                kocka.show(answer);
                almak.setApples(9, AlmaTabla.GIVE);
                almak.showDigit(answer);
                say("Adj nekem " + W[answer] + " almát! Bökd meg, amelyiket nekem adod.");
                muse.cheer(true);
                showGiveButton();
                break;
            }
            case 4: { // ki dobott nagyobbat?
                setDice(2);
                kocka.setLabels(new String[]{"Anna", "Kis sárkány"});
                busy = true;
                muse.doAction(MuseView.A_THROW);
                play(sDobas, 1f);
                kocka.roll(v -> {
                    answer = v[0] > v[1] ? 0 : v[0] < v[1] ? 1 : 2;
                    almak.setGroups(v[0], v[1], new String[]{"Anna", "Kis sárkány", "?"});
                    say("Melyikünk dobott nagyobbat?");
                    muse.doAction(MuseView.A_THINK);
                    showWhoChoices(v[0], v[1]);
                    busy = false;
                }, null);
                break;
            }
            default: { // összeadás
                setDice(2);
                kocka.setLabels(new String[]{"Anna", "Kis sárkány"});
                busy = true;
                muse.doAction(MuseView.A_THROW);
                play(sDobas, 1f);
                int[] forced = {1 + rnd.nextInt(5), 1 + rnd.nextInt(5)};
                kocka.roll(v -> {
                    answer = v[0] + v[1];
                    almak.setGroups(v[0], v[1], new String[]{"Anna", "Kis sárkány", "+"});
                    say("Neked " + W[v[0]] + " almád van, nekem " + W[v[1]] + ". Mennyi van együtt?");
                    muse.doAction(MuseView.A_THINK);
                    showNumberChoices(answer, 2, 10);
                    busy = false;
                }, forced);
                break;
            }
        }
    }

    private void hideChoices() {
        choiceRow.removeAllViews();
        choiceRow.setVisibility(View.GONE);
        rollBtn.setVisibility(View.VISIBLE);
    }

    private void showChoiceRow() {
        rollBtn.setVisibility(View.GONE);
        choiceRow.setVisibility(View.VISIBLE);
    }

    private void addChoice(View v, int widthDp, Runnable onClick) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(widthDp), px(80));
        lp.leftMargin = lp.rightMargin = px(7);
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
        for (int o : opts) addChoice(choice(String.valueOf(o)), 86, () -> answerNumber(o));
    }

    private void showDiceChoices(int right) {
        List<Integer> opts = new ArrayList<>();
        opts.add(right);
        while (opts.size() < 3) { int o = 1 + rnd.nextInt(6); if (!opts.contains(o)) opts.add(o); }
        Collections.shuffle(opts, rnd);
        showChoiceRow();
        for (int o : opts) {
            KockaView mini = new KockaView(this);
            mini.setSkin(skin);
            mini.setPip(pip == 1 ? 0 : pip); // itt pötty kell, nem számjegy
            mini.show(o);
            mini.setBackground(round(0x00000000, 0x00000000, 10));
            addChoice(mini, 86, () -> answerNumber(o));
        }
    }

    private void showYesNo() {
        showChoiceRow();
        addChoice(choice("👍"), 110, () -> answerMistake(true));
        addChoice(choice("👎"), 110, () -> answerMistake(false));
    }

    private void showWhoChoices(int a, int b) {
        showChoiceRow();
        TextView an = choice("Anna"); an.setTextSize(20);
        TextView eq = choice("="); eq.setTextSize(28);
        TextView sa = choice("Kis\nsárkány"); sa.setTextSize(17);
        addChoice(an, 104, () -> answerNumber(0));
        addChoice(eq, 74, () -> answerNumber(2));
        addChoice(sa, 104, () -> answerNumber(1));
    }

    private void showGiveButton() {
        showChoiceRow();
        TextView give = choice("Odaadom! 🧺");
        give.setTextSize(24);
        give.setBackground(round(0xFFFFD668, 0xFFF2A82A, 30));
        give.setTextColor(0xFF6B3A06);
        addChoice(give, 240, () -> {
            int g = almak.getGiven();
            if (g == answer) correct("Pont " + W[answer] + " almát adtál! Köszönöm!");
            else if (g == 0) { say("Bökd meg az almákat, amiket nekem adsz!"); muse.doAction(MuseView.A_THINK); }
            else {
                wrong(g < answer ? "Hoppá! Ez csak " + W[g] + ". Nekem " + W[answer] + " kell. Adj még!"
                        : "Hoppá! Ez " + W[g] + ", az túl sok! Nekem csak " + W[answer] + " kell.");
            }
        });
    }

    private void answerMistake(boolean saysRight) {
        if (answered) return;
        boolean dragonRight = dragonGuess == answer;
        if (saysRight == dragonRight) {
            correct(dragonRight ? "Igen, " + W[answer] + "! Együtt jól számolunk!"
                    : "Igazad van, tévedtem! Ez " + W[answer] + ". Köszönöm, hogy kijavítottál!");
        } else {
            wrong("Hoppá! Számoljuk meg együtt!");
            almak.countAllSlowly();
        }
    }

    private void answerNumber(int n) {
        if (answered) return;
        if (n == answer) {
            switch (level) {
                case 2: correct("Igen! Ezen a kockán " + W[answer] + " pötty van!"); kocka.show(answer); kocka.setVisibility(View.VISIBLE); break;
                case 4: correct(answer == 0 ? "Igen, te dobtál nagyobbat!" : answer == 1 ? "Igen, én dobtam nagyobbat!" : "Igen, egyformák!"); break;
                case 5: correct("Igen! Együtt " + W[answer] + " almánk van!"); almak.showDigit(answer); break;
                default: correct("Igen, " + W[answer] + "! " + PRAISE[rnd.nextInt(PRAISE.length)]); break;
            }
        } else {
            switch (level) {
                case 1: wrong("Hoppá! Számoljuk meg együtt!"); almak.countAllSlowly(); break;
                case 2: wrong("Hoppá! Számoljuk meg a pöttyöket: " + W[answer] + " kell."); almak.setApples(answer, AlmaTabla.AUTO); h.postDelayed(() -> almak.showDigit(answer), answer * 520L + 600); break;
                case 4: wrong("Hoppá! Számoljuk meg együtt mindkettőt!"); break;
                default: wrong("Hoppá! Számoljuk meg együtt az összeset!"); break;
            }
        }
    }

    private void correct(String text) {
        answered = true;
        play(sJo, 0.9f);
        boolean secret = rnd.nextInt(8) == 0; // titkos meglepetés
        if (secret) {
            say(text + " Titkos meglepetés: aranyszivárvány, és kapsz két almát! 🍎🍎");
            muse.doAction(MuseView.A_RAINBOW);
            addApple(2);
        } else {
            say(text + " Kapsz egy almát! 🍎");
            muse.doAction(MuseView.A_CHEER);
            addApple(1);
        }
        progress++;
        if (progress >= 5) {
            progress = 0;
            if (level < 5) {
                level++;
                h.postDelayed(() -> {
                    play(sSzint, 1f);
                    say("Szintet léptél! Jön a " + level + ". szint: " + LEVELS[level - 1] + "!");
                    muse.doAction(MuseView.A_STARS);
                }, 2600);
            } else {
                h.postDelayed(() -> {
                    play(sSzint, 1f);
                    say("Minden szintet megcsináltál! Te vagy a számok kapitánya! 👑");
                    muse.doAction(MuseView.A_STARS);
                }, 2600);
            }
        }
        saveProgress();
        showLevel();
        h.postDelayed(() -> {
            hideChoices();
            rollBtn.setText("✨ Új feladat!");
        }, 1200);
    }

    private void wrong(String text) {
        play(sHoppa, 0.8f);
        muse.doAction(MuseView.A_OOPS);
        say(text);
    }

    // ------------------------------------------------------------ kockagyűjtemény

    private void openPanel() {
        if (panel != null) return;
        FrameLayout root = (FrameLayout) getWindow().getDecorView().findViewById(android.R.id.content);
        panel = new FrameLayout(this);
        panel.setBackgroundColor(0x99000000);
        panel.setOnClickListener(v -> closePanel());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(18), px(16), px(18), px(16));
        box.setBackground(round(0xFFFFF8E6, 0xFFE9DDBF, 26));
        box.setOnClickListener(v -> { });

        box.addView(label("Kockáim"));
        LinearLayout skins = new LinearLayout(this);
        skins.setGravity(Gravity.CENTER);
        for (int i = 0; i < KockaView.SKIN_NAMES.length; i++) {
            final int k = i;
            boolean open = applesEver >= KockaView.SKIN_NEED[i];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            KockaView mini = new KockaView(this);
            mini.setSkin(i);
            mini.setPip(pip);
            mini.show(5);
            mini.setAlpha(open ? 1f : 0.35f);
            if (i == skin) mini.setBackground(round(0x55FFD668, 0xFFF2A82A, 14));
            cell.addView(mini, new LinearLayout.LayoutParams(px(58), px(58)));
            TextView n = new TextView(this);
            n.setTextSize(11);
            n.setTextColor(TEAL_DARK);
            n.setGravity(Gravity.CENTER);
            n.setText(open ? KockaView.SKIN_NAMES[i] : "🔒 " + KockaView.SKIN_NEED[i] + " 🍎");
            cell.addView(n);
            cell.setOnClickListener(v -> {
                if (!open) { say("Ehhez még " + (KockaView.SKIN_NEED[k] - applesEver) + " almát kell gyűjteni!"); return; }
                skin = k; prefs.edit().putInt("skin", skin).apply(); kocka.setSkin(skin);
                closePanel(); openPanel();
            });
            skins.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        box.addView(skins);

        box.addView(label("Mi legyen a kockán?"));
        LinearLayout pips = new LinearLayout(this);
        pips.setGravity(Gravity.CENTER);
        for (int i = 0; i < KockaView.PIP_NAMES.length; i++) {
            final int k = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            KockaView mini = new KockaView(this);
            mini.setSkin(skin);
            mini.setPip(i);
            mini.show(4);
            if (i == pip) mini.setBackground(round(0x55FFD668, 0xFFF2A82A, 14));
            cell.addView(mini, new LinearLayout.LayoutParams(px(62), px(62)));
            TextView n = new TextView(this);
            n.setTextSize(12);
            n.setTextColor(TEAL_DARK);
            n.setGravity(Gravity.CENTER);
            n.setText(KockaView.PIP_NAMES[i]);
            cell.addView(n);
            cell.setOnClickListener(v -> {
                pip = k; prefs.edit().putInt("pip", pip).apply(); kocka.setPip(pip);
                closePanel(); openPanel();
            });
            pips.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        box.addView(pips);

        TextView info = new TextView(this);
        info.setTextSize(13);
        info.setTextColor(0xFF4E8F88);
        info.setGravity(Gravity.CENTER);
        info.setPadding(0, px(10), 0, px(6));
        info.setText("Eddig összesen " + applesEver + " almát gyűjtöttél. Az almákkal a 🍎 gombon etetheted a kis sárkányt.");
        box.addView(info);
        TextView ok = choice("Kész");
        ok.setTextSize(20);
        ok.setOnClickListener(v -> closePanel());
        box.addView(ok, new LinearLayout.LayoutParams(-1, px(54)));

        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        bp.leftMargin = bp.rightMargin = px(18);
        panel.addView(box, bp);
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(20);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextColor(TEAL_DARK);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(8), 0, px(8));
        return t;
    }

    private void closePanel() {
        if (panel == null) return;
        ((android.view.ViewGroup) panel.getParent()).removeView(panel);
        panel = null;
    }

    @Override
    public void onBackPressed() {
        if (panel != null) { closePanel(); return; }
        super.onBackPressed();
    }

    // ------------------------------------------------------------ rázás = dobás

    @Override
    public void onSensorChanged(SensorEvent e) {
        float g = (float) Math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH;
        long now = SystemClock.uptimeMillis();
        if (g > 2.3f && now - lastShake > 1500) {
            lastShake = now;
            if (panel == null && rollBtn.getVisibility() == View.VISIBLE) onMainButton();
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        Sensor acc = sm != null ? sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
        if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
        stage.post(() -> setDice(kocka.getCount()));
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (sp != null) sp.release();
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
