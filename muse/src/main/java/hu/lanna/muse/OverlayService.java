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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Lebegő mód: a kis sárkány mindig a többi app fölött marad (a kezdőgomb sem tünteti el),
 * így a gyerek nem tudja véletlenül elnyomni. Kék nézet, Kockakaland és esti rutin váltható benne.
 * Kilépni csak az értesítés „Kilépés” gombjával lehet; ha elhúzzák az értesítést, azonnal visszajön.
 */
public class OverlayService extends Service {

    public static final String ACTION_STOP = "hu.lanna.muse.STOP";
    public static final String ACTION_HIDE = "hu.lanna.muse.HIDE"; // amíg a szerkesztő nyitva van
    private static final String ACTION_RENOTIFY = "hu.lanna.muse.RENOTIFY";
    private static final String CHANNEL = "muse";

    public static volatile String lastError;
    public static volatile boolean visible; // látszik-e most a lebegő ablak

    private WindowManager wm;
    private FrameLayout root;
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
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_HIDE.equals(action) && shown) {
            shown = false;
            removeWindow();
            return START_NOT_STICKY;
        }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, buildNotification());
            }
        } catch (Throwable e) {
            lastError = "A kis sárkány nem tudott megjelenni: " + e.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }
        init();
        if (!shown && !ACTION_RENOTIFY.equals(action)) show();
        scheduleRutin();
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        // a meglévő csatorna nevét is frissíti
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "A kis sárkány", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        // Android 14-től a folyamatos értesítés is elhúzható: ilyenkor újra kirakjuk, mert ez a kijárat
        PendingIntent again = PendingIntent.getService(this, 2,
                new Intent(this, OverlayService.class).setAction(ACTION_RENOTIFY), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = new Notification.Builder(this, CHANNEL);
        if (Rutin.fut(this)) { // valódi visszaszámláló, az állapotsorban pedig a hátralévő percek száma
            int m = Rutin.hatra(this);
            boolean all = Rutin.mindKesz(this);
            String t = all ? "Minden kész, jöhet az alvás!" : Rutin.terelo(this) + " Még hátravan: " + Rutin.hatravan(this) + ".";
            nb.setSmallIcon(numberIcon(m > 0 ? String.valueOf(m) : "!"))
                    .setContentTitle("⏳ Esti rutin: " + Rutin.idoSzoveg(this))
                    .setContentText(t)
                    .setStyle(new Notification.BigTextStyle().bigText(t))
                    .setWhen(Rutin.vege(this)).setShowWhen(true)
                    .setUsesChronometer(true).setChronometerCountDown(true);
        } else {
            nb.setSmallIcon(android.R.drawable.star_on)
                    .setContentTitle("A kis sárkány itt van ✨")
                    .setContentText("A „Kilépés” gombbal lehet elküldeni");
        }
        return nb
                .setOnlyAlertOnce(true)
                .setDeleteIntent(again)
                .addAction(new Notification.Action.Builder(null, "Kilépés", stop).build())
                .setOngoing(true)
                .build();
    }

    private static Icon numberIcon(String s) {
        Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(s.length() > 1 ? 80 : 92);
        new Canvas(b).drawText(s, 48, 48 - (p.ascent() + p.descent()) / 2, p);
        return Icon.createWithBitmap(b);
    }

    private boolean rutinShown; // az értesítés most a rutint mutatja

    /** Futó esti rutinnál percenként frissíti az értesítést (akkor is, ha épp más nézet látszik). */
    private void scheduleRutin() {
        handler.removeCallbacks(rutinTick);
        handler.post(rutinTick);
    }

    private final Runnable rutinTick = new Runnable() {
        @Override public void run() {
            boolean fut = Rutin.fut(OverlayService.this);
            if (fut || rutinShown) getSystemService(NotificationManager.class).notify(1, buildNotification());
            rutinShown = fut;
            if (!fut) return;
            long left = (Rutin.vege(OverlayService.this) - System.currentTimeMillis()) % 60_000;
            if (left <= 0) left += 60_000;
            handler.postDelayed(this, left + 200);
        }
    };

    private void init() {
        if (receiversOn) return;
        receiversOn = true;
        dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        dm.registerDisplayListener(displayListener, handler);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, f);
    }

    /** Kikapcsolt képernyőnél ne szóljon a zene, és a rázás se dobjon. */
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            boolean on = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            if (game != null && screen == GAME) { if (on) game.resume(); else game.pause(); }
            if (rutin != null) { if (on) rutin.resume(); else rutin.pause(); }
            if (reteg != null && screen != RUTIN) { if (on) reteg.indul(screen == GAME); else reteg.megall(); }
            if (on) scheduleRutin();
        }
    };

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
        windowCtx = ctx;
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);

        root = new FrameLayout(ctx);
        kek = new KekNezet(ctx, () -> showScreen(GAME), () -> showScreen(RUTIN));
        root.addView(kek.getView(), new FrameLayout.LayoutParams(-1, -1));

        // a Kockakaland ugyanebben a lebegő ablakban, a kék nézet fölött
        game = new KockaJatek(ctx, () -> showScreen(KEK));
        game.getView().setVisibility(View.GONE);
        root.addView(game.getView(), new FrameLayout.LayoutParams(-1, -1));
        reteg = new AjandekReteg(ctx, new AjandekReteg.Gazda() {
            @Override public void ajandekUzenet(String s) {
                if (kek != null) kek.ajandekUzenet(s);
                if (game != null) game.ajandekUzenet(s);
            }
            @Override public void ajandekOrom() { if (screen == GAME) game.ajandekOrom(); else kek.ajandekOrom(); }
        });
        root.addView(reteg, new FrameLayout.LayoutParams(-1, -1));
        reteg.setElevation(20 * ctx.getResources().getDisplayMetrics().density);
        showScreen(screen); // kijelzőváltás után ott folytatja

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
            visible = true;
        } catch (Throwable e) {
            int failed = displayId;
            removeWindow();
            lastError = "Ezen a kijelzőn (" + failed + ") nem engedi a rendszer: " + e.getMessage();
            if (failed != Display.DEFAULT_DISPLAY) attachTo(dm.getDisplay(Display.DEFAULT_DISPLAY));
            else stopSelf();
        }
    }

    private static final int KEK = 0, GAME = 1, RUTIN = 2;
    private int screen = KEK;
    private Context windowCtx;
    private KekNezet kek;
    private KockaJatek game;
    private AjandekReteg reteg; // ajándékok a kék nézet és a játék fölött
    private RutinNezet rutin; // csak addig létezik, amíg látszik

    /** Váltás a kék nézet, a Kockakaland és az esti rutin között; ami nem látszik, nem is rajzol. */
    private void showScreen(int s) {
        if (root == null) return;
        screen = s;
        if (s == RUTIN && rutin == null) {
            rutin = new RutinNezet(windowCtx, () -> showScreen(KEK),
                    () -> startActivity(new Intent(this, RutinSzerkeszto.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)),
                    this::scheduleRutin);
            root.addView(rutin.getView(), new FrameLayout.LayoutParams(-1, -1));
        } else if (s != RUTIN) closeRutin();
        kek.getView().setVisibility(s == KEK ? View.VISIBLE : View.GONE);
        game.getView().setVisibility(s == GAME ? View.VISIBLE : View.GONE);
        if (s == GAME) game.resume(); else game.pause();
        if (s == KEK) kek.refresh();
        if (s == RUTIN) reteg.megall(); else reteg.indul(s == GAME); // az esti rutint ne zavarja meg
    }

    private void closeRutin() {
        if (rutin == null) return;
        rutin.destroy();
        if (root != null) root.removeView(rutin.getView());
        rutin = null;
    }

    private void removeWindow() {
        visible = false;
        closeRutin();
        if (reteg != null) { reteg.megall(); reteg = null; }
        if (game != null) { game.destroy(); game = null; }
        if (kek != null) { kek.destroy(); kek = null; }
        if (root != null && wm != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        root = null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (receiversOn) {
            dm.unregisterDisplayListener(displayListener);
            unregisterReceiver(screenReceiver);
        }
        removeWindow();
        super.onDestroy();
    }
}
