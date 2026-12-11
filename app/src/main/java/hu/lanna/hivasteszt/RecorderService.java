package hu.lanna.hivasteszt;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Előtérszolgáltatás: a kiválasztott hangforrásról rögzít, amíg le nem állítod. */
public class RecorderService extends Service {

    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String EXTRA_SOURCE = "source";
    public static final String EXTRA_SOURCE_NAME = "sourceName";

    private static final String CHANNEL_ID = "felvetel";
    private static final int NOTIF_ID = 1;

    public static volatile boolean isRecording = false;

    private MediaRecorder recorder;
    private File currentFile;
    private long startMs;
    private long levelSum = 0;
    private int levelCount = 0;
    private int levelMax = 0;
    private int lastLevel = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable meter = new Runnable() {
        @Override
        public void run() {
            if (recorder == null) return;
            try {
                int amp = recorder.getMaxAmplitude(); // 0..32767
                lastLevel = amp;
                levelSum += amp;
                levelCount++;
                if (amp > levelMax) levelMax = amp;
            } catch (Exception ignored) { }
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.notify(NOTIF_ID, buildNotification());
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopRecording();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(action) && !isRecording) {
            createChannel();
            startMs = System.currentTimeMillis();
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            int source = intent.getIntExtra(EXTRA_SOURCE, MediaRecorder.AudioSource.MIC);
            String sourceName = intent.getStringExtra(EXTRA_SOURCE_NAME);
            if (!startRecording(source, sourceName)) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    private boolean startRecording(int source, String sourceName) {
        File dir = MainActivity.recordingsDir(this);
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        String kisegito = MainActivity.isAccessibilityOn(this) ? "kisegito-BE" : "kisegito-KI";
        currentFile = new File(dir, stamp + "_" + sourceName + "_" + kisegito + ".m4a");
        levelSum = 0; levelCount = 0; levelMax = 0; lastLevel = 0;
        try {
            recorder = new MediaRecorder();
            recorder.setAudioSource(source);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(1);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setOutputFile(currentFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            isRecording = true;
            handler.postDelayed(meter, 1000);
            return true;
        } catch (Exception e) {
            MainActivity.lastError = "Nem sikerült elindítani a felvételt (" + sourceName + "): " + e.getMessage();
            releaseRecorder();
            if (currentFile != null) currentFile.delete();
            isRecording = false;
            return false;
        }
    }

    private void stopRecording() {
        handler.removeCallbacks(meter);
        if (recorder != null) {
            try { recorder.stop(); } catch (Exception ignored) { }
            releaseRecorder();
            writeStats();
        }
        isRecording = false;
    }

    private void writeStats() {
        if (currentFile == null || !currentFile.exists()) return;
        int avg = levelCount > 0 ? (int) (levelSum / levelCount) : 0;
        File stats = new File(currentFile.getAbsolutePath() + ".txt");
        try (FileWriter w = new FileWriter(stats)) {
            w.write(avg + ";" + levelMax);
        } catch (Exception ignored) { }
    }

    private void releaseRecorder() {
        try { if (recorder != null) recorder.release(); } catch (Exception ignored) { }
        recorder = null;
    }

    private void createChannel() {
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Felvétel", NotificationManager.IMPORTANCE_LOW);
        ch.setSound(null, null);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        Intent stop = new Intent(this, RecorderService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_IMMUTABLE);
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_IMMUTABLE);

        long sec = (System.currentTimeMillis() - startMs) / 1000;
        String time = String.format(Locale.US, "%d:%02d", sec / 60, sec % 60);
        String text = "Idő: " + time + "   Hangszint: " + MainActivity.levelBar(lastLevel);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Tesztfelvétel fut")
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Leállítás", stopPi).build())
                .build();
    }

    @Override
    public void onDestroy() {
        if (isRecording) stopRecording();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
