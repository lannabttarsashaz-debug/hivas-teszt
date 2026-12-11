package hu.lanna.emlekezteto;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** "Leállítottam" gomb vagy az értesítés elhúzása: leáll a rezgés, eltűnik az értesítés. */
public class DoneReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Alerter.stopVibration(c);
        c.getSystemService(NotificationManager.class).cancel(Alerter.NOTIF_ID);
    }
}
