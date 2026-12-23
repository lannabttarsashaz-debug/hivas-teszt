package hu.lanna.muse;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Anna gyűjteménye: csillagok (5 csillag = egy ajándék, amit a ChatGPT rajzol, lásd Ajandek) és almák (etetéshez).
 * A kék nézet és a Kockakaland ugyanezt használja.
 */
final class Gyujtes {
    private Gyujtes() {}

    /** A régi eszközök: újat már nem lehet nyerni belőlük, de amit Anna megszerzett, az megmaradt. */
    static final String[] EMOJI = {"🪮", "🧼", "🪥", "🍼", "🧸", "🩹", "🎀", "🎈", "⚽", "🛁", "🧦", "☂️", "📖", "🛏️", "🌙"};
    static final int PER = 5;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("gyujtes", Context.MODE_PRIVATE); }

    static int stars(Context c) { return p(c).getInt("stars", 0); }

    /** Hány régi eszközt nyert meg Anna az ajándékok bevezetése előtt. */
    static int regi(Context c) {
        if (!p(c).contains("regi")) p(c).edit().putInt("regi", Math.min(EMOJI.length, stars(c) / PER)).apply();
        return p(c).getInt("regi", 0);
    }

    /** Hány csillag van már meg a következő ajándékból (0..4). */
    static int starsTowardNext(Context c) { return stars(c) % PER; }

    /** Egy csillag. Igaz, ha ezzel megvan az ötödik, vagyis ajándék jár. */
    static boolean addStar(Context c) {
        regi(c); // előbb rögzítsük, mi volt meg a régi eszközökből
        int now = stars(c) + 1;
        p(c).edit().putInt("stars", now).apply();
        return now % PER == 0;
    }

    static int apples(Context c) { return p(c).getInt("apples", 0); }
    static void addApple(Context c) { p(c).edit().putInt("apples", apples(c) + 1).apply(); }
    static boolean useApple(Context c) {
        int a = apples(c);
        if (a <= 0) return false;
        p(c).edit().putInt("apples", a - 1).apply();
        return true;
    }

    /** A Kockakalandban látható kis jelző: 5 csillaghely a következő ajándékig, plusz az almák. */
    static String progress(Context c) { return "🎁 " + csillagok(c) + "   🍎 " + apples(c); }

    static String csillagok(Context c) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0, k = starsTowardNext(c); i < PER; i++) sb.append(i < k ? "⭐" : "☆");
        return sb.toString();
    }
}
