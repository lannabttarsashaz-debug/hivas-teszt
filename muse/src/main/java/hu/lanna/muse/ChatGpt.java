package hu.lanna.muse;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * A ChatGPT hangmódjának elindítása. Mivel a ChatGPT nem ad ehhez hivatalos
 * kaput, több lehetséges utat gyűjtünk össze; a beállításokban ki lehet
 * próbálni őket, és amelyik beválik, azt jegyzi meg Muse.
 */
public class ChatGpt {

    public static final String PKG = "com.openai.chatgpt";

    public static class Way {
        public final String id, label;
        public final Intent intent;
        Way(String id, String label, Intent intent) { this.id = id; this.label = label; this.intent = intent; }
    }

    public static boolean installed(Context c) {
        try { c.getPackageManager().getPackageInfo(PKG, 0); return true; }
        catch (Exception e) { return false; }
    }

    /** Az összes kipróbálható út, a legígéretesebbtől a sima megnyitásig. */
    public static List<Way> ways(Context c) {
        PackageManager pm = c.getPackageManager();
        List<Way> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();

        // 1) asszisztens-indítás (ahogy a bekapcsológomb nyomva tartása)
        for (String action : new String[]{Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND,
                "android.intent.action.VOICE_ASSIST"}) {
            Intent i = new Intent(action).setPackage(PKG);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                if (!ri.activityInfo.exported) continue;
                String cls = ri.activityInfo.name;
                String id = action + "|" + cls;
                if (seen.contains(id)) continue;
                seen.add(id);
                Intent x = new Intent(action).setComponent(new ComponentName(PKG, cls));
                out.add(new Way(id, "Asszisztens: " + shortName(action) + " → " + simple(cls), x));
            }
        }

        // 2) a ChatGPT minden olyan nyitható képernyője, aminek a nevében hang/asszisztens szerepel
        try {
            PackageInfo info = pm.getPackageInfo(PKG, PackageManager.GET_ACTIVITIES);
            if (info.activities != null) {
                for (ActivityInfo a : info.activities) {
                    if (!a.exported || !a.enabled) continue;
                    String n = a.name.toLowerCase();
                    if (!(n.contains("voice") || n.contains("assist") || n.contains("speech") || n.contains("talk"))) continue;
                    String id = "cmp|" + a.name;
                    if (seen.contains(id)) continue;
                    seen.add(id);
                    Intent x = new Intent().setComponent(new ComponentName(PKG, a.name));
                    out.add(new Way(id, "Képernyő: " + simple(a.name), x));
                }
            }
        } catch (Exception ignored) { }

        // 3) sima megnyitás (ilyenkor a hangmód gombját kézzel kell megnyomni)
        Intent launch = pm.getLaunchIntentForPackage(PKG);
        if (launch != null) out.add(new Way("launch", "Csak a ChatGPT megnyitása (hangmód kézzel)", launch));
        return out;
    }

    /** Elindítja a megadott utat. Hamis, ha nem sikerült. */
    public static boolean start(Context c, Way w) {
        try {
            Intent i = new Intent(w.intent);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** A beállításokban kiválasztott utat indítja; ha nincs ilyen, sima megnyitás. */
    public static boolean startSaved(Context c) {
        String id = c.getSharedPreferences("muse", Context.MODE_PRIVATE).getString("way", null);
        List<Way> ws = ways(c);
        for (Way w : ws) if (w.id.equals(id) && !id.equals("launch") && start(c, w)) return true;
        for (Way w : ws) if (w.id.equals("launch") && start(c, w)) { askHelperToPress(c); return true; }
        return false;
    }

    public static final String HELPER_PKG = "hu.lanna.musesegito";

    public static boolean helperInstalled(Context c) {
        try { c.getPackageManager().getPackageInfo(HELPER_PKG, 0); return true; }
        catch (Exception e) { return false; }
    }

    /** Szól a Muse segítőnek (ha telepítve van), hogy nyomja meg a ChatGPT hangmód gombját. */
    public static void askHelperToPress(Context c) {
        c.sendBroadcast(new Intent("hu.lanna.muse.PRESS_VOICE").setPackage(HELPER_PKG));
    }

    private static String simple(String cls) {
        int i = cls.lastIndexOf('.');
        return i >= 0 ? cls.substring(i + 1) : cls;
    }

    private static String shortName(String action) {
        if (Intent.ACTION_ASSIST.equals(action)) return "ASSIST";
        if (Intent.ACTION_VOICE_COMMAND.equals(action)) return "VOICE_COMMAND";
        return "VOICE_ASSIST";
    }
}
