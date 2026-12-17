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
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/**
 * A lebegő Muse: más appok (pl. a ChatGPT) fölött ül.
 * Koppintás: aranyos mozdulat, dupla koppintás: alma, húzás: arrébb teszi,
 * két ujjal csippentés: méret, hosszan nyomva: elbújik.
 * Összecsukott telefonon átköltözik a külső kijelzőre (ha a rendszer engedi).
 */
public class OverlayService extends Service {

    public static final String ACTION_STOP = "hu.lanna.muse.STOP";
    public static final String ACTION_HIDE_FROM_HELPER = "hu.lanna.muse.HIDE";
    private boolean hiddenByHelper;

    private final android.content.BroadcastReceiver hideReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            hiddenByHelper = true;
            stopSelf();
        }
    };
    private static final String CHANNEL = "muse";
    public static volatile boolean running;
    public static volatile String lastError;

    private WindowManager wm;
    private MuseView view;
    private WindowManager.LayoutParams lp;
    private SharedPreferences prefs;
    private DisplayManager dm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int displayId = -1;
    private Context displayCtx;
    private boolean skipUntilChange;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, buildNotification());
            }
        } catch (Throwable e) {
            lastError = "Muse nem tudott lebegni: " + e.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (view == null) init();
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Lebegő Muse", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("Muse itt lebeg ✨")
                .setContentText("Hosszan nyomd meg Muset, vagy koppints a „Muse pihen” gombra, ha elbújna.")
                .addAction(new Notification.Action.Builder(null, "Muse pihen", stop).build())
                .setOngoing(true)
                .build();
    }

    // ------------------------------------------------------------ kijelzők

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

    private final Runnable recheckNow = this::moveIfNeeded;

    private void recheck() {
        handler.removeCallbacks(recheckNow);
        handler.postDelayed(recheckNow, 350);
    }

    private void moveIfNeeded() {
        if (view == null) return;
        Display target = pickDisplay();
        if (target == null) return;
        if (skipUntilChange && target.getDisplayId() == displayId) return;
        skipUntilChange = false;
        if (target.getDisplayId() == displayId || (view.isAttachedToWindow() && view.getDisplay() != null
                && view.getDisplay().getDisplayId() == target.getDisplayId())) {
            displayId = target.getDisplayId();
            return;
        }
        try { wm.removeView(view); } catch (Throwable ignored) { }
        attachTo(target);
    }

    private String posKey() { return displayId == Display.DEFAULT_DISPLAY ? "" : "_" + displayId; }

    private void attachTo(Display disp) {
        displayId = disp.getDisplayId();
        displayCtx = contextFor(disp);
        wm = (WindowManager) displayCtx.getSystemService(Context.WINDOW_SERVICE);
        view = new MuseView(displayCtx, true); // csillagos lila háttérrel, mint az appban
        view.setOnTouchListener(touch);
        final float radius = 26 * displayCtx.getResources().getDisplayMetrics().density;
        view.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        view.setClipToOutline(true);
        float d = displayCtx.getResources().getDisplayMetrics().density;
        String k = posKey();
        lp.x = prefs.getInt("x" + k, (int) (20 * d));
        lp.y = prefs.getInt("y" + k, (int) (displayId == Display.DEFAULT_DISPLAY ? 120 * d : 10 * d));
        setSize(prefs.getInt("size" + k, displayId == Display.DEFAULT_DISPLAY ? 170 : 140), false);
        try {
            wm.addView(view, lp);
            if (displayId != Display.DEFAULT_DISPLAY) lastError = null;
        } catch (Throwable e) {
            lastError = "A külső kijelzőre (" + displayId + ") nem engedi a rendszer: " + e.getMessage();
            if (displayId != Display.DEFAULT_DISPLAY) {
                int failed = displayId;
                attachTo(dm.getDisplay(Display.DEFAULT_DISPLAY));
                displayId = failed;
                skipUntilChange = true;
            }
        }
    }

    // ------------------------------------------------------------ megjelenítés és érintés

    private float downX, downY;
    private int startX, startY;
    private boolean moved, scaling;
    private float sizeDp;
    private ScaleGestureDetector scaleDet;
    private View.OnTouchListener touch;
    private final Runnable longPress = this::stopSelf;

    private void init() {
        running = true;
        // a Muse segítő szólhat, hogy Muse bújjon el (pl. letelt a hangmód ideje)
        android.content.IntentFilter f = new android.content.IntentFilter(ACTION_HIDE_FROM_HELPER);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(hideReceiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(hideReceiver, f);
        prefs = getSharedPreferences("muse", MODE_PRIVATE);
        dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        lp = new WindowManager.LayoutParams(10, 10,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;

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
            if (e.getPointerCount() > 1 || scaleDet.isInProgress()) {
                scaling = true;
                handler.removeCallbacks(longPress);
                return true;
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); startX = lp.x; startY = lp.y;
                    moved = false; scaling = false;
                    handler.postDelayed(longPress, 900); // hosszan nyomva elbújik
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scaling) return true;
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                        moved = true;
                        handler.removeCallbacks(longPress);
                    }
                    if (moved) {
                        lp.x = startX + (int) dx; lp.y = startY + (int) dy;
                        wm.updateViewLayout(view, lp);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(longPress);
                    if (scaling) { scaling = false; return true; }
                    if (moved) prefs.edit().putInt("x" + posKey(), lp.x).putInt("y" + posKey(), lp.y).apply();
                    else if (e.getActionMasked() == MotionEvent.ACTION_UP) view.tap();
                    return true;
            }
            return false;
        };
        dm.registerDisplayListener(displayListener, handler);
        attachTo(pickDisplay());
    }

    /** Lebegő méret dp-ben: 80-tól a képernyő méretéig. */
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
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(hideReceiver); } catch (Throwable ignored) { }
        // ha Muse elbújik, a segítő leállíthatja a ChatGPT hangmódját (ha ez be van kapcsolva nála)
        if (!hiddenByHelper) {
            sendBroadcast(new Intent("hu.lanna.muse.STOP_VOICE").setPackage(ChatGpt.HELPER_PKG));
        }
        if (dm != null) dm.unregisterDisplayListener(displayListener);
        if (view != null && wm != null) {
            try { wm.removeView(view); } catch (Throwable ignored) { }
        }
        view = null;
        running = false;
        super.onDestroy();
    }
}
