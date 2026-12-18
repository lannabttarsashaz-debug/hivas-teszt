package hu.lanna.emosegito;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Az EMO app Emo Theater képernyőjének gombjai, a képernyő méretéhez viszonyított
 * helyükkel (fekvő tájolás, az EMO-s telefon 2400×1080-as képernyőképe alapján mérve).
 */
public class Parancsok {

    public static class Gomb {
        public final String id, nev;
        public final float x, y;      // 0..1, a képernyő szélességéhez / magasságához képest
        public final boolean mozgas;  // nyíl: tovább kell nyomva tartani
        Gomb(String id, String nev, float x, float y, boolean mozgas) {
            this.id = id; this.nev = nev; this.x = x; this.y = y; this.mozgas = mozgas;
        }
    }

    public static final float TAB_ANIM_X = 441 / 2400f, TAB_Y = 146 / 1080f;
    public static final float TAB_SONGS_X = 609 / 2400f;

    public static final Map<String, Gomb> MIND = new LinkedHashMap<>();

    private static void anim(String id, String nev, int col, int row) {
        float[] xs = {445, 591, 738, 884};
        float[] ys = {272, 460, 648, 828};
        MIND.put(id, new Gomb(id, nev, xs[col] / 2400f, ys[row] / 1080f, false));
    }

    static {
        anim("harag", "Mérges", 0, 0);
        anim("izgatott", "Izgatott", 1, 0);
        anim("vidam", "Vidám", 2, 0);
        anim("morcos", "Morcos", 3, 0);
        anim("szomoru", "Szomorú", 0, 1);
        anim("ijedt", "Ijedt", 1, 1);
        anim("meglepett", "Meglepett", 2, 1);
        anim("mi", "Mi van?", 3, 1);
        anim("puszi", "Puszi", 0, 2);
        anim("olel", "Ölelés", 1, 2);
        anim("szia", "Szia", 2, 2);
        anim("alszik", "Alszik", 3, 2);
        anim("anim13", "4. sor 1. (ágy+nap)", 0, 3);
        anim("anim14", "4. sor 2. (kesztyű)", 1, 3);
        anim("anim15", "4. sor 3. (fogkefe)", 2, 3);
        anim("anim16", "4. sor 4. (pohár)", 3, 3);
        MIND.put("elore", new Gomb("elore", "Előre", 1687 / 2400f, 450 / 1080f, true));
        MIND.put("hatra", new Gomb("hatra", "Hátra", 1684 / 2400f, 812 / 1080f, true));
        MIND.put("balra", new Gomb("balra", "Balra", 1499 / 2400f, 632 / 1080f, true));
        MIND.put("jobbra", new Gomb("jobbra", "Jobbra", 1870 / 2400f, 632 / 1080f, true));
    }

    /** Az AI-nak szóló rövid lista: azonosító = jelentés. */
    public static String lista() {
        StringBuilder b = new StringBuilder();
        for (Gomb g : MIND.values()) b.append(g.id).append(" = ").append(g.nev).append('\n');
        return b.toString();
    }
}
