package hu.lanna.hivasteszt;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    static volatile String lastError = null;

    private static final int[] SOURCES = {
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.CAMCORDER
    };
    private static final String[] SOURCE_CODES = {"MIC", "HIVASMOD", "BESZED", "VIDEO"};
    private static final String[] SOURCE_LABELS = {
            "1. Mikrofon (alap)",
            "2. Hívás mód",
            "3. Beszédfelismerés",
            "4. Videós mikrofon"
    };

    private static final int ROSE = Color.parseColor("#B76E79");
    private static final int DARK = Color.parseColor("#3A2E39");

    private TextView kisegitoStatus;
    private Button startStop;
    private TextView errorText;
    private RadioGroup sourceGroup;
    private LinearLayout listBox;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean wasRecording = false;

    private MediaPlayer player;
    private Button playingButton;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateState();
            handler.postDelayed(this, 1000);
        }
    };

    // ---------- segédek, a szolgáltatás is használja ----------

    static File recordingsDir(Context c) {
        File dir = new File(c.getExternalFilesDir(null), "Felvetelek");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static boolean isAccessibilityOn(Context c) {
        String enabled = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.toLowerCase(Locale.ROOT)
                .contains(c.getPackageName().toLowerCase(Locale.ROOT) + "/");
    }

    static String levelBar(int amp) {
        int[] th = {150, 800, 2500, 7000, 15000};
        StringBuilder sb = new StringBuilder();
        for (int t : th) sb.append(amp >= t ? "▮" : "▯");
        return sb.toString();
    }

    // ---------- felület ----------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#FBF6F4"));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, dp(28), pad, dp(40));
        scroll.addView(root);

        TextView title = text("Hívásfelvétel teszt", 24, true);
        title.setTextColor(ROSE);
        root.addView(title);
        root.addView(text("Kihangosított hívás közben kipróbáljuk, hallatszik-e mindkét fél a felvételen.", 15, false));

        // 1. kisegítő
        root.addView(header("1. Kisegítő szolgáltatás"));
        kisegitoStatus = text("", 15, true);
        root.addView(kisegitoStatus);
        Button openA11y = button("Kisegítő lehetőségek megnyitása");
        openA11y.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(openA11y);
        root.addView(small("Ott keresd: Telepített alkalmazások → Hívásfelvétel teszt → bekapcsolás. "
                + "Ha szürke és nem engedi, nézd meg a használati útmutatót."));

        // 2. hangforrás
        root.addView(header("2. Hangforrás"));
        sourceGroup = new RadioGroup(this);
        for (int i = 0; i < SOURCES.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(1000 + i);
            rb.setText(SOURCE_LABELS[i]);
            rb.setTextSize(16);
            rb.setTextColor(DARK);
            sourceGroup.addView(rb);
        }
        sourceGroup.check(1000);
        root.addView(sourceGroup);

        // 3. felvétel
        root.addView(header("3. Felvétel"));
        startStop = button("Felvétel indítása");
        startStop.setTextSize(18);
        startStop.setOnClickListener(v -> toggleRecording());
        root.addView(startStop);
        errorText = text("", 14, false);
        errorText.setTextColor(Color.parseColor("#B00020"));
        root.addView(errorText);
        root.addView(small("Indítsd el a felvételt, utána hívj fel valakit, és kapcsold be a kihangosítást. "
                + "A hívás után a felvételt itt vagy az értesítésben állíthatod le."));

        // 4. felvételek
        root.addView(header("4. Felvételek"));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        setContentView(scroll);
        askPermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        wasRecording = RecorderService.isRecording;
        updateState();
        refreshList();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        stopPlayback();
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    private void toggleRecording() {
        if (RecorderService.isRecording) {
            startService(new Intent(this, RecorderService.class).setAction(RecorderService.ACTION_STOP));
            handler.postDelayed(this::refreshList, 700);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askPermissions();
            return;
        }
        lastError = null;
        int idx = sourceGroup.getCheckedRadioButtonId() - 1000;
        if (idx < 0 || idx >= SOURCES.length) idx = 0;
        Intent i = new Intent(this, RecorderService.class)
                .setAction(RecorderService.ACTION_START)
                .putExtra(RecorderService.EXTRA_SOURCE, SOURCES[idx])
                .putExtra(RecorderService.EXTRA_SOURCE_NAME, SOURCE_CODES[idx]);
        startForegroundService(i);
        handler.postDelayed(this::updateState, 400);
    }

    private void updateState() {
        boolean a11y = isAccessibilityOn(this);
        kisegitoStatus.setText(a11y ? "✅ Bekapcsolva" : "⭕ Kikapcsolva");
        kisegitoStatus.setTextColor(a11y ? Color.parseColor("#2E7D32") : Color.parseColor("#9E6B00"));

        boolean rec = RecorderService.isRecording;
        startStop.setText(rec ? "■  Felvétel leállítása" : "●  Felvétel indítása");
        sourceGroup.setEnabled(!rec);
        for (int i = 0; i < sourceGroup.getChildCount(); i++) sourceGroup.getChildAt(i).setEnabled(!rec);
        errorText.setText(lastError == null ? "" : lastError);

        if (wasRecording && !rec) refreshList();
        wasRecording = rec;
    }

    private void refreshList() {
        listBox.removeAllViews();
        File[] files = recordingsDir(this).listFiles((d, n) -> n.endsWith(".m4a"));
        if (files == null || files.length == 0) {
            listBox.addView(small("Még nincs felvétel."));
            return;
        }
        Arrays.sort(files, (a, b) -> b.getName().compareTo(a.getName()));
        for (File f : files) listBox.addView(row(f));
    }

    private View row(File f) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Color.parseColor("#E8D5D0"));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        card.setLayoutParams(lp);

        // név: 2026-12-11_15-40-02_MIC_kisegito-BE.m4a
        String base = f.getName().replace(".m4a", "");
        String[] p = base.split("_");
        String when = p.length > 1 ? p[0].replace("-", ".") + "  " + p[1].replace("-", ":") : base;
        String src = p.length > 2 ? sourceLabel(p[2]) : "";
        String a11y = p.length > 3 ? (p[3].endsWith("BE") ? "kisegítő BE" : "kisegítő KI") : "";

        card.addView(text(when, 16, true));
        card.addView(small(src + "  •  " + a11y + "  •  " + duration(f)));

        String stats = readStats(f);
        if (stats != null) card.addView(small(stats));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button play = button("▶ Lejátszás");
        play.setOnClickListener(v -> togglePlay(f, play));
        Button del = button("Törlés");
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("Törlöd ezt a felvételt?")
                .setPositiveButton("Törlés", (d, w) -> {
                    stopPlayback();
                    f.delete();
                    new File(f.getAbsolutePath() + ".txt").delete();
                    refreshList();
                })
                .setNegativeButton("Mégse", null)
                .show());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1);
        blp.rightMargin = dp(6);
        buttons.addView(play, blp);
        buttons.addView(del, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(buttons);
        return card;
    }

    private String sourceLabel(String code) {
        for (int i = 0; i < SOURCE_CODES.length; i++)
            if (SOURCE_CODES[i].equals(code)) return SOURCE_LABELS[i];
        return code;
    }

    private String readStats(File f) {
        File s = new File(f.getAbsolutePath() + ".txt");
        if (!s.exists()) return null;
        try {
            String[] v = new String(Files.readAllBytes(s.toPath())).trim().split(";");
            int avg = Integer.parseInt(v[0]);
            int max = Integer.parseInt(v[1]);
            String warn = max < 150 ? "  ⚠ szinte csend!" : "";
            return "Átlagos hangszint: " + levelBar(avg) + "   Csúcs: " + levelBar(max) + warn;
        } catch (Exception e) {
            return null;
        }
    }

    private String duration(File f) {
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(f.getAbsolutePath());
            String ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            r.release();
            long sec = Long.parseLong(ms) / 1000;
            return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60);
        } catch (Exception e) {
            return "?:??";
        }
    }

    private void togglePlay(File f, Button b) {
        if (player != null && playingButton == b) {
            stopPlayback();
            return;
        }
        stopPlayback();
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.prepare();
            player.start();
            playingButton = b;
            b.setText("■ Megállítás");
            player.setOnCompletionListener(mp -> stopPlayback());
        } catch (Exception e) {
            stopPlayback();
            errorText.setText("Nem sikerült lejátszani: " + e.getMessage());
        }
    }

    private void stopPlayback() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        if (playingButton != null) {
            playingButton.setText("▶ Lejátszás");
            playingButton = null;
        }
    }

    // ---------- kis UI-segédek ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(DARK);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private TextView small(String s) {
        TextView t = text(s, 13, false);
        t.setTextColor(Color.parseColor("#6B5B66"));
        return t;
    }

    private TextView header(String s) {
        TextView t = text(s, 18, true);
        t.setTextColor(ROSE);
        t.setPadding(0, dp(22), 0, dp(6));
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ROSE);
        bg.setCornerRadius(dp(10));
        b.setBackground(bg);
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }
}
