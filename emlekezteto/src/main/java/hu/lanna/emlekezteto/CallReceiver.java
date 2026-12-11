package hu.lanna.emlekezteto;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.telephony.TelephonyManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * A rendszer minden hívásállapot-változáskor szól (csörög / beszél / vége).
 * Ha egy hívás véget ért (beszél → vége), megnézi a hívásnaplóban, kivel volt,
 * és ha nem kivétel, jelez.
 */
public class CallReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (state == null) return;

        String prev = Store.lastState(c);
        // A rendszer ugyanazt az állapotot néha kétszer is elküldi – a másodikat kihagyjuk.
        if (state.equals(TelephonyManager.EXTRA_STATE_RINGING)) {
            if (!"OFFHOOK".equals(prev)) Store.setState(c, "RINGING", 0);
            return;
        }
        if (state.equals(TelephonyManager.EXTRA_STATE_OFFHOOK)) {
            if (!"OFFHOOK".equals(prev)) Store.setState(c, "OFFHOOK", System.currentTimeMillis());
            return;
        }
        if (!state.equals(TelephonyManager.EXTRA_STATE_IDLE)) return;

        Store.setState(c, "IDLE", 0);
        if (!"OFFHOOK".equals(prev)) return; // nem fogadott bejövő hívás: nem volt felvétel
        if (!Store.enabled(c)) return;

        // A hívásnapló bejegyzése pár tized másodperccel később jelenik meg, ezért várunk.
        final PendingResult pr = goAsync();
        final long offhook = Store.offhookTime(c);
        final Context app = c.getApplicationContext();
        final Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(new Runnable() {
            int probalkozas = 0;
            @Override
            public void run() {
                String[] info = lastCall(app, offhook);
                if (info == null && probalkozas < 3) {
                    probalkozas++;
                    h.postDelayed(this, 1500);
                    return;
                }
                try {
                    handleEnded(app, info);
                } finally {
                    pr.finish();
                }
            }
        }, 1200);
    }

    /** @return {szám, név, időtartam mp} vagy null, ha még nincs friss bejegyzés */
    static String[] lastCall(Context c, long offhook) {
        if (c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
            return null;
        String[] cols = {CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                CallLog.Calls.DURATION, CallLog.Calls.DATE};
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols,
                null, null, CallLog.Calls.DATE + " DESC")) {
            if (cur == null || !cur.moveToFirst()) return null;
            long date = cur.getLong(3);
            // A bejegyzés a hívás kezdetét tartalmazza; 10 percnél régebbi = még nem írta be.
            if (offhook > 0 && date < offhook - 10 * 60 * 1000L) return null;
            return new String[]{cur.getString(0), cur.getString(1), String.valueOf(cur.getLong(2))};
        } catch (Exception e) {
            return null;
        }
    }

    static void handleEnded(Context c, String[] info) {
        String ido = new SimpleDateFormat("MM.dd. HH:mm", Locale.US).format(new Date());

        if (info == null) {
            // Nem tudjuk, kivel volt: biztos, ami biztos, jelzünk.
            Alerter.alert(c, null);
            Store.log(c, ido + "  ismeretlen hívás → JELZETT");
            return;
        }
        String szam = info[0];
        String nev = info[1];
        long mp = 0;
        try { mp = Long.parseLong(info[2]); } catch (Exception ignored) { }
        String kivel = (nev != null && !nev.isEmpty()) ? nev : (szam == null || szam.isEmpty() ? "rejtett szám" : szam);

        String kivetel = Store.kivetelNev(c, szam);
        if (kivetel != null) {
            Store.log(c, ido + "  " + kivel + " → kivétel, nem jelzett");
            return;
        }
        if (mp == 0 && Store.skipUnconnected(c)) {
            Store.log(c, ido + "  " + kivel + " → nem jött létre, nem jelzett");
            return;
        }
        Alerter.alert(c, kivel);
        Store.log(c, ido + "  " + kivel + " → JELZETT");
    }
}
