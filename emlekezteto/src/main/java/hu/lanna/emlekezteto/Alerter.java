package hu.lanna.emlekezteto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/**
 * A jelzés: erős rezgés + felugró értesítés, HANG NÉLKÜL.
 * A hangerőhöz és a hangmódhoz (néma/rezgő/hang) soha nem nyúl.
 */
public class Alerter {

    static final String CHANNEL_ID = "emlekezteto_v1";
    static final int NOTIF_ID = 7;

    // szünet, rezgés, szünet, rezgés ... (ezredmásodperc) – kb. 5 másodperc
    private static final long[] MINTA = {0, 900, 250, 900, 250, 900, 250, 1600};

    public static void alert(Context c, String kivel) {
        vibrate(c);
        notify(c, kivel);
    }

    static Vibrator vibrator(Context c) {
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager vm = c.getSystemService(VibratorManager.class);
            return vm.getDefaultVibrator();
        }
        return (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
    }

    private static void vibrate(Context c) {
        Vibrator v = vibrator(c);
        if (v == null || !v.hasVibrator()) return;
        VibrationEffect effect = VibrationEffect.createWaveform(MINTA, -1);
        // "Ébresztő" típusú rezgés: néma módban is rezeg, de hangot nem ad.
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM));
        } else {
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            v.vibrate(effect, aa);
        }
    }

    public static void stopVibration(Context c) {
        Vibrator v = vibrator(c);
        if (v != null) v.cancel();
    }

    static void createChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                "Felvétel leállítása", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Hívás után felugró emlékeztető");
        ch.setSound(null, null);          // soha nem csilingel
        ch.enableVibration(false);         // a rezgést mi indítjuk, ébresztőként
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    private static void notify(Context c, String kivel) {
        createChannel(c);
        Intent done = new Intent(c, DoneReceiver.class);
        PendingIntent donePi = PendingIntent.getBroadcast(c, 1, done,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent open = new Intent(c, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(c, 2, open, PendingIntent.FLAG_IMMUTABLE);

        String text = kivel == null || kivel.isEmpty()
                ? "Vége a hívásnak – állítsd le az órán a felvételt."
                : "Vége a hívásnak (" + kivel + ") – állítsd le az órán a felvételt.";

        Notification n = new Notification.Builder(c, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏹ Állítsd le a felvételt!")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openPi)
                .setDeleteIntent(donePi)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, "✓ Leállítottam", donePi).build())
                .build();
        c.getSystemService(NotificationManager.class).notify(NOTIF_ID, n);
    }
}
