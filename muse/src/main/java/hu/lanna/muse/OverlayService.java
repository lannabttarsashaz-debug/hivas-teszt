package hu.lanna.muse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Teljes képernyős Muse más appok (pl. a ChatGPT hangmódja) fölött, csillagos háttérrel.
 * Koppintás: aranyos mozdulat, dupla koppintás: alma, gomb: tánc. Elküldeni az értesítésből lehet.
 * Ha a ChatGPT-t is Muse indította, megvárja, amíg a segítő elindítja a hangmódot,
 * és csak utána takarja el a képernyőt (különben a segítő nem tudna a gombra koppintani).
 */
public class OverlayService extends Service {

    public static final String ACTION_STOP = "hu.lanna.muse.STOP";
    public static final String ACTION_HIDE_FROM_HELPER = "hu.lanna.muse.HIDE";
    public static final String ACTION_VOICE_STARTED = "hu.lanna.muse.VOICE_STARTED";
    public static final String EXTRA_WAIT = "waitForVoice";
    private static final String CHANNEL = "muse";
    private static final long MAX_WAIT_MS = 7000;

    public static volatile boolean running;
    public static volatile String lastError;

    private WindowManager wm;
    private FrameLayout root;
    private MuseView muse;
    private WindowManager.LayoutParams lp;
    private DisplayManager dm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int displayId = -1;
    private boolean shown, hiddenByHelper, receiversOn;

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
            lastError = "Muse nem tudott megjelenni: " + e.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }
        init();
        if (!shown) {
            boolean wait = intent != null && intent.getBooleanExtra(EXTRA_WAIT, false);
            handler.removeCallbacks(showNow);
            handler.postDelayed(showNow, wait ? MAX_WAIT_MS : 0);
        }
        return START_NOT_STICKY;
    }

    private final Runnable showNow = this::show;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (ACTION_HIDE_FROM_HELPER.equals(i.getAction())) {
                hiddenByHelper = true;
                stopSelf();
            } else if (ACTION_VOICE_STARTED.equals(i.getAction())) {
                // a segítő megnyomta a hangmód gombját: kicsit később Muse előjön
                handler.removeCallbacks(showNow);
                handler.postDelayed(showNow, 700);
            }
        }
    };

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Muse", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("Muse itt van ✨")
                .setContentText("Kilépés: a jobb felső ✕-et tartsd nyomva 3 mp-ig, vagy koppints ide: „Muse pihen”.")
                .addAction(new Notification.Action.Builder(null, "Muse pihen", stop).build())
                .setOngoing(true)
                .build();
    }

    private void init() {
        if (receiversOn) return;
        receiversOn = true;
        running = true;
        dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        IntentFilter f = new IntentFilter();
        f.addAction(ACTION_HIDE_FROM_HELPER);
        f.addAction(ACTION_VOICE_STARTED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
        dm.registerDisplayListener(displayListener, handler);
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

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { recheck(); }
        @Override public void onDisplayRemoved(int id) { recheck(); }
        @Override public void onDisplayChanged(int id) { recheck(); }
    };

    private final Runnable recheckNow = () -> {
        if (!shown) return;
        Display d = pickDisplay();
        if (d != null && d.getDisplayId() != displayId) { removeWindow(); attachTo(d); }
    };

    private void recheck() {
        handler.removeCallbacks(recheckNow);
        handler.postDelayed(recheckNow, 350);
    }

    // ------------------------------------------------------------ megjelenítés

    private void show() {
        if (shown) return;
        shown = true;
        attachTo(pickDisplay());
    }

    private void attachTo(Display disp) {
        displayId = disp.getDisplayId();
        Context ctx = createDisplayContext(disp);
        if (Build.VERSION.SDK_INT >= 30) {
            ctx = ctx.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        final float dp = ctx.getResources().getDisplayMetrics().density;

        root = new FrameLayout(ctx);
        final MuseView m = new MuseView(ctx, true);
        muse = m;
        root.addView(m, new FrameLayout.LayoutParams(-1, -1));

        // koppintás: aranyos mozdulat (hosszú nyomásra nem bújik el, hogy a gyerek ne zárja be véletlenül)
        m.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && m.hitsDragon(e.getX(), e.getY())) m.tap();
            return true;
        });

        // táncgomb, ugyanúgy, mint az appban
        final TextView dance = new TextView(ctx);
        dance.setGravity(Gravity.CENTER);
        dance.setTextSize(30);
        dance.setTextColor(0xFFFFF4D6);
        styleDance(dance, false, dp);
        dance.setOnClickListener(v -> styleDance(dance, m.toggleDance(), dp));
        int size = (int) (72 * dp);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(size, size, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        blp.bottomMargin = (int) (36 * dp);
        root.addView(dance, blp);

        // kilépés: a jobb felső ✕-et 3 másodpercig nyomva kell tartani (3-2-1), így a gyerek nem zárja be véletlenül
        final TextView exit = new TextView(ctx);
        exit.setGravity(Gravity.CENTER);
        exit.setTextSize(20);
        exit.setTextColor(0xCCFFF4D6);
        exit.setText("✕");
        GradientDrawable xb = new GradientDrawable();
        xb.setShape(GradientDrawable.OVAL);
        xb.setColor(0x443D2A6B);
        xb.setStroke((int) (1.5f * dp), 0x77D8B76A);
        exit.setBackground(xb);
        final int[] count = {3};
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            count[0]--;
            if (count[0] <= 0) { stopSelf(); return; }
            exit.setText(String.valueOf(count[0]));
            handler.postDelayed(tick[0], 1000);
        };
        exit.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    count[0] = 3;
                    exit.setText("3");
                    exit.setTextColor(0xFFFFE9A8);
                    handler.postDelayed(tick[0], 1000);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(tick[0]);
                    exit.setText("✕");
                    exit.setTextColor(0xCCFFF4D6);
                    return true;
            }
            return true;
        });
        int xs = (int) (48 * dp);
        FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams(xs, xs, Gravity.TOP | Gravity.END);
        xlp.topMargin = (int) (40 * dp);
        xlp.rightMargin = (int) (16 * dp);
        root.addView(exit, xlp);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        try {
            wm.addView(root, lp);
            lastError = null;
        } catch (Throwable e) {
            lastError = "Ezen a kijelzőn (" + displayId + ") nem engedi a rendszer: " + e.getMessage();
            if (displayId != Display.DEFAULT_DISPLAY) attachTo(dm.getDisplay(Display.DEFAULT_DISPLAY));
        }
    }

    private static void styleDance(TextView b, boolean on, float dp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(on ? 0xFFD8A53A : 0x553D2A6B);
        bg.setStroke((int) (2 * dp), on ? 0xFFFFE9A8 : 0x99D8B76A);
        b.setBackground(bg);
        b.setText(on ? "♫" : "♪");
    }

    private void removeWindow() {
        if (root != null && wm != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        root = null;
        muse = null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (receiversOn) {
            try { unregisterReceiver(receiver); } catch (Throwable ignored) { }
            dm.unregisterDisplayListener(displayListener);
        }
        removeWindow();
        // ha Muse elbújik, a segítő leállíthatja a ChatGPT hangmódját (ha ez be van kapcsolva nála)
        if (!hiddenByHelper) {
            sendBroadcast(new Intent("hu.lanna.muse.STOP_VOICE").setPackage(ChatGpt.HELPER_PKG));
        }
        running = false;
        super.onDestroy();
    }
}
