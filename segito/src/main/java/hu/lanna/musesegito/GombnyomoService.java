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

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            requestedAt = System.currentTimeMillis();
            h.removeCallbacks(fallback);
            h.postDelayed(tryNow, 1200);
            h.postDelayed(fallback, 3500);
        }
    };

    private final Runnable tryNow = () -> attempt(false);
    private final Runnable fallback = () -> attempt(true);

    @Override
    protected void onServiceConnected() {
        IntentFilter f = new IntentFilter(ACTION_PRESS);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
    }

    private boolean pending() {
        return requestedAt > 0 && System.currentTimeMillis() - requestedAt < WINDOW_MS;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (!pending() || e.getPackageName() == null || !CHATGPT.contentEquals(e.getPackageName())) return;
        h.removeCallbacks(tryNow);
        h.postDelayed(tryNow, 400); // várunk, hogy a képernyő felépüljön
    }

    private void attempt(boolean allowTapFallback) {
        if (!pending()) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !CHATGPT.contentEquals(root.getPackageName())) return;
        AccessibilityNodeInfo btn = findVoiceButton(root);
        if (btn != null && btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            done();
            return;
        }
        if (allowTapFallback) {
            // ha nem találtuk név szerint: koppintás a jobb felső sarokba, ahol a gomb van
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float x = dm.widthPixels * 0.877f, y = dm.heightPixels * 0.083f;
            Path p = new Path();
            p.moveTo(x, y);
            dispatchGesture(new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
            done();
        }
    }

    private void done() {
        requestedAt = 0;
        h.removeCallbacksAndMessages(null);
    }

    /** Először név alapján keres, aztán a jobb felső sarokban lévő gombot veszi. */
    private AccessibilityNodeInfo findVoiceButton(AccessibilityNodeInfo root) {
        String[] words = {"voice", "hang", "beszél", "beszel", "audio"};
        AccessibilityNodeInfo byName = null, topRight = null;
        int bestX = -1;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        Rect r = new Rect();
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            for (int i = 0; i < n.getChildCount(); i++) q.add(n.getChild(i));
            if (!n.isClickable() || !n.isVisibleToUser()) continue;
            String desc = (String.valueOf(n.getContentDescription()) + " " + n.getViewIdResourceName()).toLowerCase();
            boolean mic = desc.contains("dikt") || desc.contains("mikrofon") || desc.contains("microphone") || desc.contains("dictat");
            n.getBoundsInScreen(r);
            if (!mic) for (String w : words) if (desc.contains(w)) { byName = n; break; }
            if (r.top < dm.heightPixels * 0.15f && r.centerX() > dm.widthPixels * 0.7f && r.centerX() > bestX) {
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
        super.onDestroy();
    }
}
