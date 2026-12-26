package com.pocketbros;

import android.app.Application;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class PocketBrosApp extends Application {
    public static final String TAG = "PocketBros";
    private static final Object LOG_LOCK = new Object();
    private static PocketBrosApp instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        ensureDirs();
        log("PocketBros " + BuildConfig.VERSION_NAME + " started");
    }

    public static PocketBrosApp get() {
        return instance;
    }

    public File getImageFsDir() {
        return new File(getFilesDir(), "imagefs");
    }

    public File getGameDir() {
        return new File(getFilesDir(), "game");
    }

    public File getSavesDir() {
        return new File(getFilesDir(), "saves");
    }

    public File getLogsDir() {
        return new File(getFilesDir(), "logs");
    }

    public File getRuntimeCacheDir() {
        return new File(getFilesDir(), "runtime_cache");
    }

    public File getWineLogFile() {
        return new File(getLogsDir(), "wine.log");
    }

    public File getAppLogFile() {
        return new File(getLogsDir(), "pocketbros.log");
    }

    public File getGameLogHtmlFile() {
        return new File(getSavesDir(), "log.html");
    }

    public void ensureDirs() {
        getImageFsDir().mkdirs();
        getGameDir().mkdirs();
        new File(getSavesDir(), "savegames").mkdirs();
        getLogsDir().mkdirs();
        getRuntimeCacheDir().mkdirs();
    }

    public static void log(String msg) {
        Log.i(TAG, msg);
        PocketBrosApp app = instance;
        if (app == null) return;
        synchronized (LOG_LOCK) {
            try {
                File f = app.getAppLogFile();
                f.getParentFile().mkdirs();
                String ts = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
                try (PrintWriter pw = new PrintWriter(new FileWriter(f, true))) {
                    pw.println(ts + " " + msg);
                }
            } catch (Exception ignored) {
            }
        }
    }
}
