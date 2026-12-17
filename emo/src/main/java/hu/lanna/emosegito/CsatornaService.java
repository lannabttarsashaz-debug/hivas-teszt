package hu.lanna.emosegito;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * A „fül”: folyamatosan figyeli az ntfy.sh csatornát. Ha az AI parancsot küld
 * (pl. „vidam”), továbbadja a Kéznek. Közben ébren tartja a képernyőt.
 */
public class CsatornaService extends Service {

    public static final String ACTION_STOP = "hu.lanna.emosegito.STOP";
    public static volatile boolean fut;
    private volatile boolean leall;
    private Thread szal;
    private PowerManager.WakeLock wl;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel("emo") == null) {
            nm.createNotificationChannel(new NotificationChannel("emo", "EMO segéd", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, CsatornaService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "emo")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("EMO segéd figyel 👀")
                .setContentText("Az AI parancsait továbbadja EMO-nak.")
                .addAction(new Notification.Action.Builder(null, "Leállítás", stop).build())
                .setOngoing(true).build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1, n);
        } catch (Throwable e) {
            Naplo.add(this, "Nem tudott elindulni: " + e.getMessage());
            stopSelf();
            return START_NOT_STICKY;
        }
        if (szal == null) {
            fut = true;
            if (getSharedPreferences("beall", MODE_PRIVATE).getBoolean("ebren", true)) {
                PowerManager pm = getSystemService(PowerManager.class);
                //noinspection deprecation
                wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE, "emo:ebren");
                wl.acquire(6 * 3600_000L);
            }
            szal = new Thread(this::figyel, "ntfy");
            szal.start();
        }
        return START_NOT_STICKY;
    }

    public static String csatorna(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("beall", MODE_PRIVATE);
        String t = p.getString("csatorna", null);
        if (t == null) {
            String abc = "abcdefghijkmnpqrstuvwxyz23456789";
            java.security.SecureRandom r = new java.security.SecureRandom();
            StringBuilder b = new StringBuilder("emo-");
            for (int i = 0; i < 16; i++) b.append(abc.charAt(r.nextInt(abc.length())));
            t = b.toString();
            p.edit().putString("csatorna", t).apply();
        }
        return t;
    }

    private void figyel() {
        String topic = csatorna(this);
        Naplo.add(this, "Figyelem a csatornát");
        while (!leall) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://ntfy.sh/" + topic + "/json").openConnection();
                c.setReadTimeout(90_000); // az ntfy kb. 45 mp-enként küld életjelet
                c.setConnectTimeout(15_000);
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                String line;
                while (!leall && (line = r.readLine()) != null) {
                    JSONObject o = new JSONObject(line);
                    if (!"message".equals(o.optString("event"))) continue;
                    final String msg = o.optString("message");
                    Naplo.add(this, "Parancs jött: " + msg);
                    h.post(() -> {
                        EmoKezService k = EmoKezService.peldany;
                        if (k == null) Naplo.add(this, "A Kéz nincs bekapcsolva (Kisegítő lehetőségek)!");
                        else k.parancs(msg);
                    });
                }
            } catch (Throwable e) {
                if (!leall) Naplo.add(this, "Kapcsolat megszakadt, újrapróbálom (" + e.getClass().getSimpleName() + ")");
            } finally {
                if (c != null) c.disconnect();
            }
            if (!leall) try { Thread.sleep(3000); } catch (InterruptedException ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        leall = true;
        fut = false;
        if (szal != null) szal.interrupt();
        if (wl != null && wl.isHeld()) wl.release();
        Naplo.add(this, "Figyelés leállítva");
        super.onDestroy();
    }
}
