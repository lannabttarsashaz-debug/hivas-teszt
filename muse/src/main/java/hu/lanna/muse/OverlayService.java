package hu.lanna.muse;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A lebegő Muse: más appok (pl. a Claude) fölött ül, és a hangra beszél.
 * Automatikus módban a háttérben figyel, és magától előbújik, amikor
 * a Claude (vagy a ChatGPT) hangmódja elindul, majd elbújik, ha véget ér.
 */
public class OverlayService extends Service {

    public static final String ACTION_STOP = "hu.lanna.muse.STOP";        // mindent leállít
    public static final String ACTION_MANUAL = "hu.lanna.muse.MANUAL";    // lebegés most, kézzel
    public static final String ACTION_HIDE = "hu.lanna.muse.HIDE";        // kézi lebegés vége (auto marad)
    public static final String ACTION_AUTO_ON = "hu.lanna.muse.AUTO_ON";
    public static final String ACTION_AUTO_OFF = "hu.lanna.muse.AUTO_OFF";
    private static final String CHANNEL = "muse";

    /** Az appok, amelyek hangmódjára Muse előbújik (ha van használati hozzáférés). */
    static final Set<String> VOICE_APPS = new HashSet<>(Arrays.asList(
            "com.anthropic.claude", "com.openai.chatgpt"));

    public static volatile boolean running;   // a szolgáltatás fut
    public static volatile boolean shownNow;  // Muse épp látszik
    public static volatile boolean autoMode;  // automatikus mód be
    public static volatile String lastError;

    private boolean manual;      // kézzel indított lebegés (nem bújik el magától)
    private boolean inited;

    private WindowManager wm;
    private MuseView view;
    private AudioMeter meter;
    private WindowManager.LayoutParams lp;
    private SharedPreferences prefs;
    private AudioManager am;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(a)) {
            prefs().edit().putBoolean("auto", false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!startAsForeground()) { stopSelf(); return START_NOT_STICKY; }
        init();
        if (ACTION_AUTO_ON.equals(a)) {
            autoMode = true;
            prefs.edit().putBoolean("auto", true).apply();
            handler.removeCallbacks(watch);
            handler.post(watch);
        } else if (ACTION_AUTO_OFF.equals(a)) {
            autoMode = false;
            prefs.edit().putBoolean("auto", false).apply();
            handler.removeCallbacks(watch);
            if (!manual) { stopSelf(); return START_NOT_STICKY; }
        } else if (ACTION_HIDE.equals(a)) {
            manual = false;
            if (autoShown || shownNow) suppress = true; // ebben a beszélgetésben már ne bújjon elő újra
            hide();
            autoShown = false;
            if (!autoMode) { stopSelf(); return START_NOT_STICKY; }
        } else { // kézi lebegés
            manual = true;
            show();
        }
        updateNotification();
        return START_NOT_STICKY;
    }

    private SharedPreferences prefs() {
        if (prefs == null) prefs = getSharedPreferences("muse", MODE_PRIVATE);
        return prefs;
    }

    // ------------------------------------------------------------ értesítés

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Lebegő Muse", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(autoMode ? ACTION_HIDE : ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String title = shownNow ? "Muse itt lebeg ✨" : "Muse figyel 👀";
        String text = autoMode
                ? "Előbújik, amikor a Claude vagy a ChatGPT hangmódja elindul."
                : "Koppints a „Muse pihen” gombra, ha elbújna.";
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Muse pihen", stop).build())
                .setOngoing(true)
                .build();
    }

    private boolean startAsForeground() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(1, buildNotification());
            }
            return true;
        } catch (Throwable e) {
            lastError = "Muse nem tudott elindulni a háttérben: nyisd meg egyszer az appot. (" + e.getMessage() + ")";
            return false;
        }
    }

    private void updateNotification() {
        try { getSystemService(NotificationManager.class).notify(1, buildNotification()); } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------ hangmód figyelése

    private long lastVoice;
    private boolean autoShown, suppress;

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (!autoMode) return;
            long now = System.currentTimeMillis();
            if (voiceModeActive()) {
                lastVoice = now;
                if (!shownNow && !suppress) { show(); autoShown = true; updateNotification(); }
            } else if (now - lastVoice > 4000) {
                suppress = false;
                if (shownNow && autoShown && !manual) { hide(); autoShown = false; updateNotification(); }
            }
            handler.postDelayed(this, 800);
        }
    };

    /** Igaz, ha épp hangalapú beszélgetés megy (nem telefonhívás), és – ha tudjuk – a Claude/ChatGPT van elöl. */
    private boolean voiceModeActive() {
        int mode = am.getMode();
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE) return false; // valódi hívás
        boolean comm = mode == AudioManager.MODE_IN_COMMUNICATION;
        boolean rec = false;
        try {
            List<AudioRecordingConfiguration> list = am.getActiveRecordingConfigurations();
            for (AudioRecordingConfiguration r : list) {
                int src = r.getClientAudioSource();
                if (src == MediaRecorder.AudioSource.VOICE_COMMUNICATION
                        || src == MediaRecorder.AudioSource.VOICE_RECOGNITION) { rec = true; break; }
            }
        } catch (Throwable ignored) { }
        if (!comm && !rec) return false;
        if (!hasUsageAccess(this)) return true; // nem tudjuk, melyik app: elég a hangjel
        String fg = foregroundApp();
        return fg == null || VOICE_APPS.contains(fg);
    }

    private String fgCache;
    private long fgCacheAt;

    private String foregroundApp() {
        long now = System.currentTimeMillis();
        if (now - fgCacheAt < 1500) return fgCache;
        fgCacheAt = now;
        try {
            UsageStatsManager usm = getSystemService(UsageStatsManager.class);
            UsageEvents ev = usm.queryEvents(now - 6 * 3600_000L, now);
            UsageEvents.Event e = new UsageEvents.Event();
            String last = null;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    String pkg = e.getPackageName();
                    if (!getPackageName().equals(pkg)) last = pkg;
                }
            }
            fgCache = last;
        } catch (Throwable ignored) {
            fgCache = null;
        }
        return fgCache;
    }

    static boolean hasUsageAccess(Context c) {
        try {
            AppOpsManager ops = c.getSystemService(AppOpsManager.class);
            int m = Build.VERSION.SDK_INT >= 29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return m == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable e) {
            return false;
        }
    }

    // ------------------------------------------------------------ kijelzők (összecsukva a külső kijelzőre költözik)

    private DisplayManager dm;
    private int displayId = -1;
    private Context displayCtx;
    private boolean skipUntilChange;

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
        if (view == null || !shownNow) return;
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

    /** Létrehozza és kirakja Muset a megadott kijelzőre. */
    private void attachTo(Display disp) {
        displayId = disp.getDisplayId();
        displayCtx = contextFor(disp);
        wm = (WindowManager) displayCtx.getSystemService(Context.WINDOW_SERVICE);
        view = new MuseView(displayCtx, false);
        view.setOnTouchListener(touch);
        float d = displayCtx.getResources().getDisplayMetrics().density;
        String k = posKey();
        lp.x = prefs.getInt("x" + k, (int) (20 * d));
        lp.y = prefs.getInt("y" + k, (int) (displayId == Display.DEFAULT_DISPLAY ? 120 * d : 10 * d));
        setSize(prefs.getInt("size" + k, displayId == Display.DEFAULT_DISPLAY ? 150 : 140), false);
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

    // ------------------------------------------------------------ megjelenítés

    private void init() {
        if (inited) return;
        inited = true;
        running = true;
        prefs();
        am = getSystemService(AudioManager.class);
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
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        dm.registerDisplayListener(displayListener, handler);

        meter = new AudioMeter(level -> { MuseView v = view; if (v != null) v.setLevel(level); });
    }

    private void show() {
        if (shownNow) return;
        attachTo(pickDisplay());
        shownNow = true;
        meter.setSensitivity(Math.max(0.1f, prefs.getInt("sens", 50) / 50f));
        meter.start();
    }

    private void hide() {
        if (!shownNow) return;
        shownNow = false;
        meter.stop();
        if (view != null && wm != null) {
            try { wm.removeView(view); } catch (Throwable ignored) { }
        }
        view = null;
        displayId = -1;
    }

    private float downX, downY;
    private int startX, startY;
    private boolean moved, scaling;
    private float sizeDp;
    private ScaleGestureDetector scaleDet;
    private View.OnTouchListener touch;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener = (sp, key) -> {
        if (("size" + posKey()).equals(key) && !scaling && shownNow) setSize(sp.getInt(key, 150), true);
        if ("sens".equals(key) && meter != null) meter.setSensitivity(Math.max(0.1f, sp.getInt("sens", 50) / 50f));
    };

    /** Lebegő méret dp-ben: 80-tól a képernyő méretéig. */
    private void setSize(float dp, boolean update) {
        Context c = displayCtx != null ? displayCtx : this;
        float d = c.getResources().getDisplayMetrics().density;
        float max = Math.max(c.getResources().getDisplayMetrics().widthPixels,
                c.getResources().getDisplayMetrics().heightPixels) / d;
        sizeDp = Math.max(80, Math.min(max, dp));
        lp.width = (int) (sizeDp * d);
        lp.height = (int) (sizeDp * d);
        if (update && view != null && shownNow) {
            try { wm.updateViewLayout(view, lp); } catch (Throwable ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        hide();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        if (dm != null) dm.unregisterDisplayListener(displayListener);
        running = false;
        autoMode = false;
        super.onDestroy();
    }
}
