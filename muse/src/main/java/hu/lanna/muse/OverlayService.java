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

    private void showBubble() {
        prefs = getSharedPreferences("muse", MODE_PRIVATE);
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        view = new MuseView(this, false);

        float d = getResources().getDisplayMetrics().density;
        sizeDp = prefs.getInt("size", 150);
        lp = new WindowManager.LayoutParams(10, 10,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = prefs.getInt("x", (int) (20 * d));
        lp.y = prefs.getInt("y", (int) (120 * d));
        setSize(sizeDp, false);

        // két ujjal csippentve nagyítható / kicsinyíthető
        scaleDet = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector det) {
                setSize(sizeDp * det.getScaleFactor(), true);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector det) {
                prefs.edit().putInt("size", Math.round(sizeDp)).apply();
            }
        });

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        view.setOnTouchListener((v, e) -> {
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
                    if (moved) prefs.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                    else view.tap();
                    return true;
            }
            return false;
        });
        // a beállításokban húzott méret azonnal érvényes
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        wm.addView(view, lp);
        running = true;

        meter = new AudioMeter(level -> view.setLevel(level));
        meter.setSensitivity(Math.max(0.1f, prefs.getInt("sens", 50) / 50f));
        meter.start();
    }

    private float downX, downY;
    private int startX, startY;
    private boolean moved, scaling;
    private float sizeDp;
    private ScaleGestureDetector scaleDet;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener = (sp, key) -> {
        if ("size".equals(key) && !scaling) setSize(sp.getInt("size", 150), true);
    };

    /** Lebegő méret dp-ben: 80-tól a képernyő szélességéig. */
    private void setSize(float dp, boolean update) {
        float d = getResources().getDisplayMetrics().density;
        float max = Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels) / d;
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
        if (meter != null) meter.stop();
        if (view != null && wm != null) {
            try { wm.removeView(view); } catch (Throwable ignored) { }
        }
        view = null;
        super.onDestroy();
    }
}
