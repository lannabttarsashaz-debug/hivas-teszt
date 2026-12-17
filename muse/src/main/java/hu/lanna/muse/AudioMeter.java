package hu.lanna.muse;

import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.Looper;

/**
 * A telefon hangkimenetének (minden app összekevert hangjának) szintjét figyeli.
 * Nem használja a mikrofont, így nem zavarja a Claude hangmódját.
 */
public class AudioMeter {

    public interface Listener { void onLevel(float level); }

    private final Handler h = new Handler(Looper.getMainLooper());
    private Listener listener;
    private Visualizer vis;
    private byte[] buf;
    private float sensitivity = 1f;
    private String error;

    public AudioMeter(Listener l) { listener = l; }

    public void setSensitivity(float s) { sensitivity = s; }

    public void setListener(Listener l) { listener = l; }

    public String getError() { return error; }

    public boolean start() {
        stop();
        try {
            vis = new Visualizer(0); // 0 = a teljes hangkimenet
            vis.setEnabled(false);
            int[] range = Visualizer.getCaptureSizeRange();
            int size = Math.min(1024, range[1]);
            vis.setCaptureSize(size);
            vis.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            vis.setEnabled(true);
            buf = new byte[size];
            error = null;
            h.post(poll);
            return true;
        } catch (Throwable e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
            vis = null;
            return false;
        }
    }

    public void stop() {
        h.removeCallbacks(poll);
        if (vis != null) {
            try { vis.setEnabled(false); vis.release(); } catch (Throwable ignored) { }
            vis = null;
        }
    }

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            Visualizer v = vis;
            if (v == null) return;
            float level = 0;
            try {
                if (v.getWaveForm(buf) == Visualizer.SUCCESS) {
                    double sum = 0;
                    for (byte b : buf) { int x = (b & 0xFF) - 128; sum += x * x; }
                    double rms = Math.sqrt(sum / buf.length) / 128.0; // 0..1
                    level = (float) ((rms * sensitivity - 0.015) / 0.22);
                    if (level < 0) level = 0;
                    if (level > 1) level = 1;
                }
            } catch (Throwable ignored) { }
            listener.onLevel(level);
            h.postDelayed(this, 45);
        }
    };
}
