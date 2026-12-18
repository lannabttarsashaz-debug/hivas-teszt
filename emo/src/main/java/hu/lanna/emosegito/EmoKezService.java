package hu.lanna.emosegito;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;

/**
 * A „kéz”: az EMO appban koppint a gombokra. Csak akkor nyom, ha az EMO app van
 * elöl fekvő tájolásban (Emo Theater), máshová soha nem koppint.
 */
public class EmoKezService extends AccessibilityService {

    public static final String EMO_PKG = "com.livingai.emopet";
    public static volatile EmoKezService peldany;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final ArrayDeque<String> sor = new ArrayDeque<>();
    private boolean dolgozik;

    @Override
    protected void onServiceConnected() {
        peldany = this;
        Naplo.add(this, "Kéz bekapcsolva");
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    @Override
    public boolean onUnbind(android.content.Intent i) {
        peldany = null;
        return super.onUnbind(i);
    }

    /** Parancsok sorba állítása, pl. "szia, vidam, elore". */
    public void parancs(String szoveg) {
        if (szoveg == null) return;
        for (String p : szoveg.toLowerCase().split("[,;\\s]+")) {
            p = p.trim();
            if (p.isEmpty()) continue;
            if (sor.size() > 10) break; // ne gyűljön fel végtelen sok
            sor.add(p);
        }
        if (!dolgozik) kovetkezo();
    }

    private void kovetkezo() {
        String p = sor.poll();
        if (p == null) { dolgozik = false; return; }
        dolgozik = true;
        long varj = vegrehajt(p);
        h.postDelayed(this::kovetkezo, varj);
    }

    /** Végrehajt egy parancsot; visszaadja, mennyit várjunk a következőig (ms). */
    private long vegrehajt(String id) {
        Parancsok.Gomb g = Parancsok.MIND.get(id);
        if (g == null) { Naplo.add(this, "Ismeretlen parancs: " + id); return 100; }
        Rect r = emoAblak();
        if (r == null) { Naplo.add(this, "Nem az EMO app van elöl → kihagyom: " + g.nev); return 100; }
        if (r.height() > r.width()) { Naplo.add(this, "Az EMO app nem fekvő (nem Emo Theater) → kihagyom"); return 100; }
        if (g.mozgas) {
            koppint(r, g.x, g.y, 900); // nyíl: kb. 1 mp-ig nyomva
            Naplo.add(this, "Mozgás: " + g.nev);
            return 1500;
        }
        koppint(r, Parancsok.TAB_ANIM_X, Parancsok.TAB_Y, 60); // biztos, ami biztos: Animations fül
        final Rect rr = r;
        h.postDelayed(() -> koppint(rr, g.x, g.y, 70), 350);
        Naplo.add(this, "Animáció: " + g.nev);
        return 3200; // egy animáció kb. ennyi ideig tart
    }

    /** Az EMO app ablakának helye, ha éppen ő a legfelső app; különben null (és naplózza, mi van elöl). */
    private Rect emoAblak() {
        String felul = null;
        try {
            for (AccessibilityWindowInfo w : getWindows()) {          // legfelső ablak van elöl a listában
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo x = w.getRoot();
                CharSequence pkg = x != null ? x.getPackageName() : null;
                if (pkg != null && EMO_PKG.contentEquals(pkg)) {
                    Rect r = new Rect();
                    w.getBoundsInScreen(r);
                    if (r.width() > 0) return r;
                }
                if (felul == null) felul = pkg != null ? pkg.toString() : "(ismeretlen)";
                break; // csak a legfelső app számít
            }
        } catch (Throwable ignored) { }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null && EMO_PKG.contentEquals(root.getPackageName())) {
            Rect r = new Rect();
            root.getBoundsInScreen(r);
            if (r.width() > 0) return r;
        }
        if (felul == null && root != null && root.getPackageName() != null) felul = root.getPackageName().toString();
        Naplo.add(this, "Elöl ez van: " + (felul == null ? "nem látom" : felul));
        return null;
    }

    private void koppint(Rect r, float fx, float fy, long ms) {
        Path p = new Path();
        p.moveTo(r.left + fx * r.width(), r.top + fy * r.height());
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
    }
}
