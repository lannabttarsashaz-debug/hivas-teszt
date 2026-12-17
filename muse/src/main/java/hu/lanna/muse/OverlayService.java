package hu.lanna.muse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/** A lebegő Muse: más appok (pl. a Claude) fölött ül, és a hangra beszél. */
public class OverlayService extends Service {

    public static final String ACTION_STOP = "hu.lanna.muse.STOP";
    private static final String CHANNEL = "muse";
    public static volatile boolean running;

    private WindowManager wm;
    private MuseView view;
    private AudioMeter meter;
    private WindowManager.LayoutParams lp;
    private SharedPreferences prefs;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startAsForeground();
        if (view == null) showBubble();
        return START_NOT_STICKY;
    }

    private void startAsForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Lebegő Muse", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("Muse itt lebeg ✨")
                .setContentText("Koppints a „Muse elrejtése” gombra, ha pihenne.")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Muse elrejtése", stop).build())
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(1, n);
        }
    }

    // --- melyik kijelzőn legyen: összecsukva a külső kijelzőre költözik
    private DisplayManager dm;
    private int displayId = -1;
    private Context displayCtx;

    private Display pickDisplay() {
        Display def = dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (def != null && def.getState() == Display.STATE_ON) return def;
        for (Display x : dm.getDisplays()) {
            if (x.getState() == Display.STATE_ON) return x;
        }
        return def;
    }

    private Context contextFor(Display disp) {
        Context c = createDisplayContext(disp);
        if (Build.VERSION.SDK_INT >= 30) {
            c = c.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        return c;
    }

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { recheck(); }
        @Override public void onDisplayRemoved(int id) { recheck(); }
        @Override public void onDisplayChanged(int id) { recheck(); }
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable recheckNow = this::moveIfNeeded;

    private void recheck() {
        handler.removeCallbacks(recheckNow);
        handler.postDelayed(recheckNow, 350); // összecsukáskor pár pillanatig váltakoznak az állapotok
    }

    private void moveIfNeeded() {
        if (view == null) return;
        Display target = pickDisplay();
        if (target == null) return;
        if (skipUntilChange && target.getDisplayId() == displayId) return;
        skipUntilChange = false;
        if (target.getDisplayId() == displayId || (view.isAttachedToWindow() && view.getDisplay() != null
                && view.getDisplay().getDisplayId() == target.getDisplayId())) { displayId = target.getDisplayId(); return; }
        try { wm.removeView(view); } catch (Throwable ignored) { }
        attachTo(target);
    }

    /** Létrehozza és kirakja Muset a megadott kijelzőre. */
    private void attachTo(Display disp) {
        displayId = disp.getDisplayId();
        displayCtx = contextFor(disp);
        wm = (WindowManager) displayCtx.getSystemService(Context.WINDOW_SERVICE);
        view = new MuseView(displayCtx, false);
        view.setOnTouchListener(touch);
        float d = displayCtx.getResources().getDisplayMetrics().density;
        String k = displayId == Display.DEFAULT_DISPLAY ? "" : "_" + displayId;
        lp.x = prefs.getInt("x" + k, (int) (20 * d));
        lp.y = prefs.getInt("y" + k, (int) (displayId == Display.DEFAULT_DISPLAY ? 120 * d : 10 * d));
        setSize(prefs.getInt("size" + k, displayId == Display.DEFAULT_DISPLAY ? 150 : 140), false);
        try {
            wm.addView(view, lp);
            lastError = displayId == Display.DEFAULT_DISPLAY ? lastError : null;
        } catch (Throwable e) {
            lastError = "A külső kijelzőre (" + displayId + ") nem engedi a rendszer: " + e.getMessage();
            if (displayId != Display.DEFAULT_DISPLAY) {
                int failed = displayId;
                attachTo(dm.getDisplay(Display.DEFAULT_DISPLAY));
                displayId = failed; // ne próbálkozzon újra, amíg nem változik valami
                skipUntilChange = true;
            }
        }
    }

    public static volatile String lastError;
    private boolean skipUntilChange;

    private android.view.View.OnTouchListener touch;

    private String posKey() { return displayId == Display.DEFAULT_DISPLAY ? "" : "_" + displayId; }

    private void showBubble() {
        prefs = getSharedPreferences("muse", MODE_PRIVATE);
        dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);

        float d = getResources().getDisplayMetrics().density;
        sizeDp = prefs.getInt("size", 150);
        lp = new WindowManager.LayoutParams(10, 10,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;

        // két ujjal csippentve nagyítható / kicsinyíthető
        scaleDet = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector det) {
                setSize(sizeDp * det.getScaleFactor(), true);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector det) {
                prefs.edit().putInt("size" + posKey(), Math.round(sizeDp)).apply();
            }
        });

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        touch = (v, e) -> {
            scaleDet.onTouchEvent(e);
            if (e.getPointerCount() > 1 || scaleDet.isInProgress()) { scaling = true; return true; }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); startX = lp.x; startY = lp.y;
                    moved = false; scaling = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scaling) return true;
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved = true;
                    if (moved) {
                        lp.x = startX + (int) dx; lp.y = startY + (int) dy;
                        wm.updateViewLayout(view, lp);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (scaling) { scaling = false; return true; }
                    if (moved) prefs.edit().putInt("x" + posKey(), lp.x).putInt("y" + posKey(), lp.y).apply();
                    else view.tap();
                    return true;
            }
            return false;
        };
        // a beállításokban húzott méret azonnal érvényes
        prefs.registerOnSharedPreferenceChangeListener(prefListener);

        attachTo(pickDisplay());
        dm.registerDisplayListener(displayListener, handler);
        running = true;

        meter = new AudioMeter(level -> { MuseView v = view; if (v != null) v.setLevel(level); });
        meter.setSensitivity(Math.max(0.1f, prefs.getInt("sens", 50) / 50f));
        meter.start();
    }

    private float downX, downY;
    private int startX, startY;
    private boolean moved, scaling;
    private float sizeDp;
    private ScaleGestureDetector scaleDet;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener = (sp, key) -> {
        if (("size" + posKey()).equals(key) && !scaling) setSize(sp.getInt(key, 150), true);
    };

    /** Lebegő méret dp-ben: 80-tól a képernyő szélességéig. */
    private void setSize(float dp, boolean update) {
        Context c = displayCtx != null ? displayCtx : this;
        float d = c.getResources().getDisplayMetrics().density;
        float max = Math.max(c.getResources().getDisplayMetrics().widthPixels,
                c.getResources().getDisplayMetrics().heightPixels) / d;
        sizeDp = Math.max(80, Math.min(max, dp));
        lp.width = (int) (sizeDp * d);
        lp.height = (int) (sizeDp * d);
        if (update && view != null) {
            try { wm.updateViewLayout(view, lp); } catch (Throwable ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        if (dm != null) dm.unregisterDisplayListener(displayListener);
        handler.removeCallbacks(recheckNow);
        if (meter != null) meter.stop();
        if (view != null && wm != null) {
            try { wm.removeView(view); } catch (Throwable ignored) { }
        }
        view = null;
        super.onDestroy();
    }
}
