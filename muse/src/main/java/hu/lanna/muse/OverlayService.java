package hu.lanna.muse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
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
 * Lebegő mód: a kis sárkány mindig a többi app fölött marad (a kezdőgomb sem tünteti el),
 * így a gyerek nem tudja véletlenül elnyomni. Kék nézet és Kockakaland váltható benne.
 * Kilépni csak az értesítés „Muse pihen” gombjával lehet.
 */
public class OverlayService extends Service {

    public static final String ACTION_STOP = "hu.lanna.muse.STOP";
    private static final String CHANNEL = "muse";

    public static volatile boolean running;
    public static volatile String lastError;

    private WindowManager wm;
    private FrameLayout root;
    private MuseView muse;
    private WindowManager.LayoutParams lp;
    private DisplayManager dm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int displayId = -1;
    private boolean shown, receiversOn;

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
        if (!shown) show();
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Muse", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("A kis sárkány itt van ✨")
                .setContentText("Kilépés: „Muse pihen”")
                .addAction(new Notification.Action.Builder(null, "Muse pihen", stop).build())
                .setOngoing(true)
                .build();
    }

    private void init() {
        if (receiversOn) return;
        receiversOn = true;
        running = true;
        dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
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

        // gombsor: 🌙 alszik/ébred, ♪ tánc, 🎲 Kockakaland, 📖 esti kaland
        android.widget.LinearLayout bar = new android.widget.LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER);
        final TextView moon = roundButton(ctx, "🌙", dp);
        final TextView dance = roundButton(ctx, "♪", dp);
        final TextView dice = roundButton(ctx, "🎲", dp);
        final TextView story = roundButton(ctx, "📖", dp);
        moon.setOnClickListener(v -> {
            styleDance(moon, m.toggleSleep(), dp);
            moon.setText("🌙");
            styleDance(dance, false, dp);
            dance.setText("♪");
        });
        dance.setOnClickListener(v -> {
            styleDance(dance, m.toggleDance(), dp);
            styleDance(moon, false, dp);
            moon.setText("🌙");
        });
        dice.setOnClickListener(v -> showGame(true));
        story.setOnClickListener(v -> {
            // az esti kaland nem lebeg: Muse elbújik, és megnyílik a mese
            startActivity(new Intent(this, KalandActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            stopSelf();
        });
        int size = (int) (70 * dp);
        for (TextView t : new TextView[]{moon, dance, dice, story}) {
            android.widget.LinearLayout.LayoutParams bl = new android.widget.LinearLayout.LayoutParams(size, size);
            bl.leftMargin = bl.rightMargin = (int) (10 * dp);
            bar.addView(t, bl);
        }
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        barLp.bottomMargin = (int) (40 * dp);
        root.addView(bar, barLp);

        // a Kockakaland ugyanebben a lebegő ablakban, a kék nézet fölött
        game = new KockaJatek(ctx, () -> showGame(false));
        game.getView().setVisibility(android.view.View.GONE);
        root.addView(game.getView(), new FrameLayout.LayoutParams(-1, -1));
        if (gameShown) showGame(true); // kijelzőváltás után ott folytatja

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

    private static TextView roundButton(Context ctx, String s, float dp) {
        TextView t = new TextView(ctx);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(28);
        t.setTextColor(0xFFFFF4D6);
        styleDance(t, false, dp);
        t.setText(s);
        t.setElevation(6 * dp);
        return t;
    }

    private KockaJatek game;
    private boolean gameShown;

    /** Váltás a kék nézet és a Kockakaland között. */
    private void showGame(boolean on) {
        gameShown = on;
        if (game == null) return;
        game.getView().setVisibility(on ? android.view.View.VISIBLE : android.view.View.GONE);
        if (on) game.resume(); else game.pause();
    }

    private void removeWindow() {
        if (game != null) { game.destroy(); game = null; }
        if (root != null && wm != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        root = null;
        muse = null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (receiversOn) dm.unregisterDisplayListener(displayListener);
        removeWindow();
        running = false;
        super.onDestroy();
    }
}
