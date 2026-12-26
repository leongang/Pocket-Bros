package com.pocketbros.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.TextView;

import com.pocketbros.runtime.PocketBrosSettings;

import java.util.Locale;

/**
 * RimDroid-style compact performance HUD overlay (Off / FPS / Full info: RAM + battery temp).
 */
public class PerfOverlayView extends TextView {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int mode = PocketBrosSettings.FPS_OVERLAY_FPS;
    private long lastFrames;
    private long lastTimeMs;
    private FrameCounter counter;
    private boolean running;

    public interface FrameCounter {
        long getFrameCount();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running || mode == PocketBrosSettings.FPS_OVERLAY_OFF) return;
            long now = System.currentTimeMillis();
            long frames = counter != null ? counter.getFrameCount() : 0;
            float dt = Math.max(0.001f, (now - lastTimeMs) / 1000f);
            float fps = Math.max(0f, (frames - lastFrames) / dt);
            lastFrames = frames;
            lastTimeMs = now;

            if (mode == PocketBrosSettings.FPS_OVERLAY_FPS) {
                setText(String.format(Locale.US, "%.0f FPS", fps));
            } else {
                ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                if (am != null) am.getMemoryInfo(mi);
                long usedMb = (mi.totalMem - mi.availMem) / (1024L * 1024L);
                long totalMb = mi.totalMem / (1024L * 1024L);
                float tempC = readBatteryTempC();
                setText(String.format(Locale.US, "%.0f FPS  •  RAM %d/%d MB  •  %.1f°C", fps, usedMb, totalMb, tempC));
            }
            handler.postDelayed(this, 1000);
        }
    };

    public PerfOverlayView(Context context) {
        this(context, null);
    }

    public PerfOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float d = getResources().getDisplayMetrics().density;
        setTextColor(0xFFF3E6C8);
        setTextSize(11.5f);
        setBackgroundColor(0x9914110E);
        setPadding((int) (8 * d), (int) (3 * d), (int) (8 * d), (int) (3 * d));
        setGravity(Gravity.CENTER_VERTICAL);
        setFocusable(false);
        setClickable(false);
    }

    public void setFrameCounter(FrameCounter fc) { this.counter = fc; }

    public void setMode(int mode) {
        this.mode = mode;
        setVisibility(mode == PocketBrosSettings.FPS_OVERLAY_OFF ? GONE : VISIBLE);
        if (running && mode != PocketBrosSettings.FPS_OVERLAY_OFF) {
            lastTimeMs = System.currentTimeMillis();
            lastFrames = counter != null ? counter.getFrameCount() : 0;
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 1000);
        }
    }

    public void start() {
        running = true;
        setMode(mode);
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(tick);
    }

    private float readBatteryTempC() {
        try {
            Intent i = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i != null) {
                return i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            }
        } catch (Exception ignored) {}
        return 0f;
    }
}
