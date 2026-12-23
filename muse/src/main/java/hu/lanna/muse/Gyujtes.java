package hu.lanna.muse;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Anna gyűjteménye: csillagok (5 csillag = egy új gondoskodó eszköz) és almák (etetéshez).
 * A kék nézet és a Kockakaland ugyanezt használja.
 */
final class Gyujtes {
    private Gyujtes() {}

    static final String[] EMOJI = {"🪮", "🧼", "🪥", "🍼", "🧸", "🩹", "🎀", "🎈", "⚽", "🛁", "🧦", "☂️", "📖", "🛏️", "🌙"};
    static final String[] NEV = {"fésű", "szappan", "fogkefe", "cumisüveg", "plüssmaci", "ragtapasz", "masni", "lufi",
            "labda", "fürdőkád", "pizsizokni", "esernyő", "mesekönyv", "ágyacska", "éjjeli lámpa"};
    static final int PER = 5, ALL = EMOJI.length;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("gyujtes", Context.MODE_PRIVATE); }

    static int stars(Context c) { return p(c).getInt("stars", 0); }
    static int tools(Context c) { return Math.min(ALL, stars(c) / PER); }
    static boolean hatched(Context c) { return stars(c) >= ALL * PER; }
    /** Hány csillag van már meg a következő eszközből (0..4). */
    static int starsTowardNext(Context c) { return hatched(c) ? PER : stars(c) % PER; }

    /** Egy csillag. Visszaadja az ezzel megszerzett eszköz számát, ALL-t ha kikelt a tojás, különben -1-et. */
    static int addStar(Context c) {
        int before = stars(c);
        if (before >= ALL * PER) return -1;
        int now = before + 1;
        p(c).edit().putInt("stars", now).apply();
        if (now % PER == 0) return now / PER == ALL ? ALL : now / PER - 1;
        return -1;
    }

    static int apples(Context c) { return p(c).getInt("apples", 0); }
    static void addApple(Context c) { p(c).edit().putInt("apples", apples(c) + 1).apply(); }
    static boolean useApple(Context c) {
        int a = apples(c);
        if (a <= 0) return false;
        p(c).edit().putInt("apples", a - 1).apply();
        return true;
    }

    /** A Kockakalandban látható kis jelző: a következő eszköz és 5 csillaghely, plusz az almák. */
    static String progress(Context c) {
        StringBuilder sb = new StringBuilder();
        if (hatched(c)) sb.append("🐣 ⭐⭐⭐⭐⭐");
        else {
            sb.append(EMOJI[tools(c)]).append(' ');
            int k = starsTowardNext(c);
            for (int i = 0; i < PER; i++) sb.append(i < k ? "⭐" : "☆");
        }
        sb.append("   🍎 ").append(apples(c));
        return sb.toString();
    }
}
