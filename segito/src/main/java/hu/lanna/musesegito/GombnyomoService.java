package hu.lanna.musesegito;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/**
 * Megnyomja a ChatGPT hangmód gombját (jobb felső sarok), de csak akkor,
 * ha Muse az elmúlt pár másodpercben kérte. Máskor nem csinál semmit.
 */
public class GombnyomoService extends AccessibilityService {

    public static final String ACTION_PRESS = "hu.lanna.muse.PRESS_VOICE";
    private static final String CHATGPT = "com.openai.chatgpt";
    private static final long WINDOW_MS = 9000; // ennyi ideig próbálkozik a kérés után

    private long requestedAt;
    private final Handler h = new Handler(Looper.getMainLooper());

    public static final String ACTION_STOP_VOICE = "hu.lanna.muse.STOP_VOICE";
    private boolean voiceSession;   // mi indítottuk a hangmódot, és még nem állítottuk le
    private final Handler timer = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver stopReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!Beallitas.stopWithMuse(GombnyomoService.this)) {
                Naplo.add(GombnyomoService.this, "Muse elbújt (a hangmód leállítása ki van kapcsolva)");
                return;
            }
            Naplo.add(GombnyomoService.this, "Muse elbújt → hangmód leállítása");
            stopVoice(false);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            requestedAt = System.currentTimeMillis();
            Naplo.add(GombnyomoService.this, "Muse kérte a gombnyomást");
            h.removeCallbacksAndMessages(null);
            h.postDelayed(() -> attempt(false), 1500);
            h.postDelayed(() -> attempt(false), 2600);
            h.postDelayed(() -> attempt(true), 4000);
        }
    };

    @Override
    protected void onServiceConnected() {
        IntentFilter f = new IntentFilter(ACTION_PRESS);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
        IntentFilter f2 = new IntentFilter(ACTION_STOP_VOICE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(stopReceiver, f2, Context.RECEIVER_EXPORTED);
        else registerReceiver(stopReceiver, f2);
        Naplo.add(this, "Segítő elindult");
    }

    private boolean pending() {
        return requestedAt > 0 && System.currentTimeMillis() - requestedAt < WINDOW_MS;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) { /* az időzített próbák intézik */ }

    /** Megkeresi a ChatGPT ablakát (akkor is, ha nem az az aktív). */
    private AccessibilityNodeInfo chatGptRoot() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r != null && r.getPackageName() != null && CHATGPT.contentEquals(r.getPackageName())) return r;
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo x = w.getRoot();
                if (x != null && x.getPackageName() != null && CHATGPT.contentEquals(x.getPackageName())) return x;
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private void attempt(boolean last) {
        if (!pending()) return;
        AccessibilityNodeInfo root = chatGptRoot();
        if (root == null) {
            Naplo.add(this, "Még nem látom a ChatGPT ablakát" + (last ? " – feladom" : ""));
            if (last) done();
            return;
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        AccessibilityNodeInfo btn = findVoiceButton(root);
        float x, y;
        if (btn != null) {
            Rect r = new Rect();
            btn.getBoundsInScreen(r);
            x = r.exactCenterX(); y = r.exactCenterY();
            Naplo.add(this, "Gomb megvan: „" + btn.getContentDescription() + "” " + r.toShortString());
        } else if (last) {
            x = dm.widthPixels * 0.877f; y = dm.heightPixels * 0.083f;
            Naplo.add(this, "Gombot nem találtam, a jobb felső sarokba koppintok");
        } else {
            Naplo.add(this, "Gombot még nem találtam");
            return;
        }
        tap(x, y);
        done();
        // szólunk Musenak, hogy most már előjöhet teljes képernyőn
        sendBroadcast(new Intent("hu.lanna.muse.VOICE_STARTED").setPackage("hu.lanna.muse"));
        // hangmód elindult: ha van időkorlát, beállítjuk
        voiceSession = true;
        timer.removeCallbacksAndMessages(null);
        int min = Beallitas.limitMinutes(this);
        if (min > 0) {
            Naplo.add(this, "Időkorlát: " + min + " perc múlva leáll");
            timer.postDelayed(() -> {
                Naplo.add(this, "Letelt az idő → hangmód leállítása");
                stopVoice(true);
            }, min * 60_000L);
        }
    }

    private void tap(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        boolean ok = dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 80)).build(), new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) { Naplo.add(GombnyomoService.this, "Koppintás kész ✓"); }
            @Override public void onCancelled(GestureDescription g) { Naplo.add(GombnyomoService.this, "A rendszer megszakította a koppintást"); }
        }, null);
        if (!ok) Naplo.add(this, "A koppintást nem engedte a rendszer");
    }

    /**
     * Leállítja a ChatGPT hangmódját: megkeresi a befejező (X) gombot és rákoppint;
     * ha nem találja, a „Vissza” gombot nyomja meg. Csak akkor, ha mi indítottuk a hangmódot.
     */
    private void stopVoice(boolean alsoHideMuse) {
        timer.removeCallbacksAndMessages(null);
        if (!voiceSession) { Naplo.add(this, "Nincs általunk indított hangmód, nem nyúlok semmihez"); return; }
        voiceSession = false;
        if (alsoHideMuse) {
            // előbb Muse elbújik, hogy a koppintás a ChatGPT-hez érjen, ne Muséhoz
            sendBroadcast(new Intent("hu.lanna.muse.HIDE").setPackage("hu.lanna.muse"));
            h.postDelayed(this::pressEnd, 900);
        } else {
            pressEnd();
        }
    }

    private void pressEnd() {
        AccessibilityNodeInfo root = chatGptRoot();
        if (root == null) { Naplo.add(this, "A ChatGPT nincs a képernyőn, nem nyomok semmit"); return; }
        AccessibilityNodeInfo end = findEndButton(root);
        if (end != null) {
            Rect r = new Rect();
            end.getBoundsInScreen(r);
            Naplo.add(this, "Befejező gomb: „" + end.getContentDescription() + "” " + r.toShortString());
            tap(r.exactCenterX(), r.exactCenterY());
        } else {
            Naplo.add(this, "Befejező gombot nem találtam → Vissza gomb");
            performGlobalAction(GLOBAL_ACTION_BACK);
        }
    }

    private AccessibilityNodeInfo findEndButton(AccessibilityNodeInfo root) {
        String[] words = {"befejez", "bezár", "leállít", "kilép", "vége", "end", "close", "exit", "stop", "hang up"};
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            for (int i = 0; i < n.getChildCount(); i++) q.add(n.getChild(i));
            if (!n.isVisibleToUser() || n.getContentDescription() == null) continue;
            String d = n.getContentDescription().toString().toLowerCase();
            if (d.contains("némít") || d.contains("mute")) continue;
            for (String w : words) if (d.contains(w)) return n;
        }
        return null;
    }

    private void done() {
        requestedAt = 0;
        h.removeCallbacksAndMessages(null);
    }

    /** A képernyő felső sávjában a legjobboldalibb gomb (ott van a hangmód), vagy név szerint. */
    private AccessibilityNodeInfo findVoiceButton(AccessibilityNodeInfo root) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        AccessibilityNodeInfo byName = null, topRight = null;
        int bestX = -1;
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        Rect r = new Rect();
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            for (int i = 0; i < n.getChildCount(); i++) q.add(n.getChild(i));
            if (!n.isVisibleToUser()) continue;
            n.getBoundsInScreen(r);
            if (r.top > dm.heightPixels * 0.18f || r.width() > dm.widthPixels * 0.5f) continue; // csak a felső sáv kis gombjai
            String desc = String.valueOf(n.getContentDescription()).toLowerCase();
            if (desc.contains("voice") || desc.contains("hangmód") || desc.contains("hang mód")) byName = n;
            if ((n.isClickable() || n.getContentDescription() != null) && r.centerX() > dm.widthPixels * 0.65f && r.centerX() > bestX) {
                bestX = r.centerX();
                topRight = n;
            }
        }
        return byName != null ? byName : topRight;
    }

    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        try { unregisterReceiver(receiver); } catch (Throwable ignored) { }
        try { unregisterReceiver(stopReceiver); } catch (Throwable ignored) { }
        timer.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
