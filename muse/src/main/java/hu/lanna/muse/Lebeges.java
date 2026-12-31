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
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;

/** A sárkányt a többi app fölött tartja. Kilépni az értesítésből lehet; ha azt elhúzzák, visszajön. */
public class Lebeges extends Service {

    private static final String KILEP = "kilep", ERTESIT = "ertesit", TANC = "tanc", CSATORNA = "sarkany";
    private static Lebeges elo;

    private final Handler h = new Handler(Looper.getMainLooper());
    private DisplayManager dm;
    private WindowManager wm;
    private Kepernyo kepernyo;
    private int kijelzo = -1;
    private boolean alszik; // kijelzőváltáskor is alva marad

    static boolean mehet(Context c) {
        return Settings.canDrawOverlays(c) && c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    static void indit(Context c, boolean tanc) { c.startForegroundService(new Intent(c, Lebeges.class).setAction(tanc ? TANC : null)); }

    /** A beállítások idejére elbújik. Igaz, ha eddig látszott. */
    static boolean elbujik() {
        if (elo == null || elo.kepernyo == null) return false;
        elo.levesz();
        return true;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        elo = this;
        Kincsek.elokeszit(this);
        dm = getSystemService(DisplayManager.class);
        dm.registerDisplayListener(kijelzok, h);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(kepernyoKiBe, f);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        String mit = i == null ? null : i.getAction();
        if (KILEP.equals(mit)) { stopSelf(); return START_NOT_STICKY; }
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, ertesites(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1, ertesites());
        } catch (RuntimeException e) { stopSelf(); return START_NOT_STICKY; }
        if (ERTESIT.equals(mit)) return START_STICKY;
        if (kepernyo == null) kitesz(valaszt());
        if (TANC.equals(mit) && kepernyo != null) kepernyo.tancolj();
        return START_STICKY; // ha a rendszer kilövi, magától visszajön (Kilépés után nem)
    }

    private PendingIntent szandek(int kod, String mit) {
        return PendingIntent.getService(this, kod, new Intent(this, Lebeges.class).setAction(mit), PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification ertesites() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        for (NotificationChannel c : nm.getNotificationChannels()) if (!c.getId().equals(CSATORNA)) nm.deleteNotificationChannel(c.getId()); // a régi appé
        nm.createNotificationChannel(new NotificationChannel(CSATORNA, "A kis sárkány", NotificationManager.IMPORTANCE_LOW));
        PendingIntent beall = PendingIntent.getActivity(this, 3, new Intent(this, Beallitasok.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CSATORNA)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("A kis sárkány itt van")
                .setContentIntent(szandek(4, null))
                .setDeleteIntent(szandek(2, ERTESIT))
                .addAction(new Notification.Action.Builder(null, "Kilépés", szandek(1, KILEP)).build())
                .addAction(new Notification.Action.Builder(null, "Beállítások", beall).build())
                .setOngoing(true)
                .build();
    }

    // ------------------------------------------------------------ ablak

    private void kitesz(Display d) {
        if (d == null) { stopSelf(); return; }
        Context c = createDisplayContext(d);
        if (Build.VERSION.SDK_INT >= 30) c = c.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 28) l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        Kepernyo k = new Kepernyo(c, alszik);
        try {
            wm.addView(k, l);
        } catch (RuntimeException e) { // ezen a kijelzőn nem engedi a rendszer: marad a fő kijelző
            k.megszun();
            if (d.getDisplayId() != Display.DEFAULT_DISPLAY) kitesz(dm.getDisplay(Display.DEFAULT_DISPLAY)); else stopSelf();
            return;
        }
        kepernyo = k;
        kijelzo = d.getDisplayId();
        k.indul();
    }

    private void levesz() {
        if (kepernyo == null) return;
        alszik = kepernyo.alszik();
        kepernyo.megszun();
        try { wm.removeViewImmediate(kepernyo); } catch (RuntimeException ignored) { }
        kepernyo = null;
    }

    /** Amelyik kijelző épp világít (összecsukható telefonon a külső is lehet). */
    private Display valaszt() {
        Display fo = dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (fo != null && fo.getState() == Display.STATE_ON) return fo;
        for (Display d : dm.getDisplays()) if (d.getState() == Display.STATE_ON) return d;
        return fo;
    }

    private final Runnable atnez = () -> {
        Display d = valaszt();
        if (kepernyo != null && d != null && d.getDisplayId() != kijelzo) { levesz(); kitesz(d); }
    };

    private final DisplayManager.DisplayListener kijelzok = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { nezd(); }
        @Override public void onDisplayRemoved(int id) { nezd(); }
        @Override public void onDisplayChanged(int id) { nezd(); }
        private void nezd() { h.removeCallbacks(atnez); h.postDelayed(atnez, 350); }
    };

    /** Kikapcsolt képernyőnél nem nézi a Drive-ot. */
    private final BroadcastReceiver kepernyoKiBe = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (kepernyo == null) return;
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) kepernyo.indul(); else kepernyo.megall();
        }
    };

    @Override
    public void onDestroy() {
        elo = null;
        h.removeCallbacksAndMessages(null);
        dm.unregisterDisplayListener(kijelzok);
        unregisterReceiver(kepernyoKiBe);
        levesz();
        super.onDestroy();
    }
}
