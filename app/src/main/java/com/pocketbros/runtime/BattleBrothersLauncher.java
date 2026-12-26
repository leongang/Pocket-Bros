package com.pocketbros.runtime;

import android.content.Context;

import com.pocketbros.PocketBrosApp;
import com.pocketbros.sysvshm.SysVSHMConnectionHandler;
import com.pocketbros.sysvshm.SysVSHMRequestHandler;
import com.pocketbros.sysvshm.SysVSharedMemory;
import com.pocketbros.xconnector.UnixSocketConfig;
import com.pocketbros.xconnector.XConnectorEpoll;
import com.pocketbros.xserver.SHMSegmentManager;
import com.pocketbros.xserver.ScreenInfo;
import com.pocketbros.xserver.XClientConnectionHandler;
import com.pocketbros.xserver.XClientRequestHandler;
import com.pocketbros.xserver.XServer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Starts the in-process X11 and SysV SHM servers, then spawns Battle Brothers under Bionic Wine
 * ARM64EC + FEXCore + Mesa Zink (audio uses the direct in-process ALSA-Oboe plugin).
 */
public final class BattleBrothersLauncher {

    public interface SessionListener {
        void onLogLine(String line);
        void onProcessExited(int exitCode);
    }

    private final Context context;
    private final PocketBrosSettings settings;

    private XServer xServer;
    private XConnectorEpoll xConnector;
    private XConnectorEpoll shmConnector;
    private SysVSharedMemory sysVSharedMemory;
    private Process wineProcess;
    private Thread logThread;
    private volatile boolean stopping;

    public BattleBrothersLauncher(Context context, PocketBrosSettings settings) {
        this.context = context.getApplicationContext();
        this.settings = settings;
    }

    public XServer startEnvironment() {
        int w = settings.getScreenWidth();
        int h = settings.getScreenHeight();
        File imageFs = RuntimeInstaller.getImageFsDir(context);
        // Ensure Mesa shader cache dir exists
        new File(imageFs, "usr/tmp/mesa_cache").mkdirs();

        String rootPath = imageFs.getAbsolutePath();

        // Ensure drive D: and Documents\Battle Brothers symlinks exist
        RuntimeInstaller.ensureDriveLinks(context);

        // 1. In-process X11 Server
        xServer = new XServer(new ScreenInfo(w, h));
        sysVSharedMemory = new SysVSharedMemory();
        xServer.setSHMSegmentManager(new SHMSegmentManager(sysVSharedMemory));

        UnixSocketConfig xSocket = UnixSocketConfig.createSocket(rootPath, UnixSocketConfig.XSERVER_PATH);
        xConnector = new XConnectorEpoll(xSocket, new XClientConnectionHandler(xServer), new XClientRequestHandler());
        xConnector.setInitialInputBufferCapacity(262144);
        xConnector.setCanReceiveAncillaryMessages(true);
        xConnector.start();

        // 2. SysV Shared Memory Server
        UnixSocketConfig shmSocket = UnixSocketConfig.createSocket(rootPath, UnixSocketConfig.SYSVSHM_SERVER_PATH);
        shmConnector = new XConnectorEpoll(shmSocket, new SysVSHMConnectionHandler(sysVSharedMemory), new SysVSHMRequestHandler());
        shmConnector.start();

        PocketBrosApp.log("Environment started: X11 " + w + "x" + h
                + " xsock=" + xSocket.path + " shmsock=" + shmSocket.path);
        return xServer;
    }

    public void launchGame(SessionListener listener) throws IOException {
        File imageFs = RuntimeInstaller.getImageFsDir(context);
        File wineDir = RuntimeInstaller.getWineDir(context);
        File gameDir = new File(context.getFilesDir(), "game");
        File savesDir = new File(context.getFilesDir(), "saves");
        File win32Dir = new File(gameDir, "win32");

        // Ensure Mesa shader cache dir exists
        new File(imageFs, "usr/tmp/mesa_cache").mkdirs();

        String rootPath = imageFs.getAbsolutePath();
        String shmSocketPath = new File(rootPath, UnixSocketConfig.SYSVSHM_SERVER_PATH).getAbsolutePath();

        BattleBrothersLaunchConfig cfg = new BattleBrothersLaunchConfig.Builder()
                .screenSize(settings.getScreenWidth(), settings.getScreenHeight())
                .imageFsDir(rootPath)
                .wineDir(wineDir.getAbsolutePath())
                .gameDir(gameDir.getAbsolutePath())
                .savesDir(savesDir.getAbsolutePath())
                .sysvShmSocketPath(shmSocketPath)
                .driverMode(settings.getDriver())
                .fexPreset(settings.getFexPreset())
                .flagGl30(settings.isGl30Enabled())
                .flagNoHwCursor(settings.isNoHwCursor())
                .flagNoSound(settings.isNoSound())
                .extraEnvVars(settings.getExtraEnvVars())
                .wrapperIcdPath(RuntimeInstaller.getWrapperIcdFile(context).getAbsolutePath())
                .adrenoToolsHooksPath(new File(imageFs, "usr/lib").getAbsolutePath())
                .turnipV27Dir(RuntimeInstaller.getTurnipV27Dir(context).getAbsolutePath())
                .turnipV27LibName(RuntimeInstaller.getTurnipV27LibName(context))
                .build();

        Map<String, String> env = cfg.buildEnv();
        List<String> cmd = cfg.buildCommand();

        File wineLog = PocketBrosApp.get().getWineLogFile();
        wineLog.getParentFile().mkdirs();
        PrintWriter logOut = new PrintWriter(new FileWriter(wineLog, false), true);
        logOut.println("=== Pocket Bros Launch ===");
        logOut.println("CMD: " + cmd);
        for (Map.Entry<String, String> e : env.entrySet()) {
            logOut.println("ENV " + e.getKey() + "=" + e.getValue());
        }
        logOut.println("==========================");

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(win32Dir.isDirectory() ? win32Dir : gameDir);
        pb.redirectErrorStream(true);
        pb.environment().putAll(env);

        stopping = false;
        wineProcess = pb.start();
        PocketBrosApp.log("Spawned Wine PID process: " + cmd);

        logThread = new Thread(() -> {
            int exitCode = -1;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(wineProcess.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    logOut.println(line);
                    if (listener != null) listener.onLogLine(line);
                }
                exitCode = wineProcess.waitFor();
            } catch (Exception e) {
                logOut.println("[PocketBros] Process read error: " + e.getMessage());
            } finally {
                logOut.println("=== Process exited with code " + exitCode + " ===");
                logOut.close();
                if (listener != null && !stopping) listener.onProcessExited(exitCode);
            }
        }, "PocketBros-WineLog");
        logThread.setDaemon(true);
        logThread.start();
    }

    public XServer getXServer() {
        return xServer;
    }

    public void stop() {
        stopping = true;
        // Ask wineserver to shut down cleanly first
        try {
            File imageFs = RuntimeInstaller.getImageFsDir(context);
            File wineDir = RuntimeInstaller.getWineDir(context);
            File wineserver = new File(wineDir, "bin/wineserver");
            if (wineserver.exists()) {
                ProcessBuilder pb = new ProcessBuilder(wineserver.getAbsolutePath(), "-k");
                Map<String, String> env = pb.environment();
                env.put("WINEPREFIX", new File(imageFs, "home/xuser/.wine").getAbsolutePath());
                env.put("LD_LIBRARY_PATH",
                        new File(imageFs, "usr/lib").getAbsolutePath() + ":"
                                + new File(wineDir, "lib/wine/aarch64-unix").getAbsolutePath() + ":"
                                + new File(wineDir, "lib").getAbsolutePath() + ":/system/lib64");
                Process killProc = pb.start();
                killProc.waitFor(2, TimeUnit.SECONDS);
            }
        } catch (Exception ignored) {}

        if (wineProcess != null) {
            try {
                if (!wineProcess.waitFor(2, TimeUnit.SECONDS)) {
                    wineProcess.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                wineProcess.destroyForcibly();
            }
            wineProcess = null;
        }
        if (shmConnector != null) { shmConnector.stop(); shmConnector = null; }
        if (xConnector != null) { xConnector.stop(); xConnector = null; }
        if (sysVSharedMemory != null) { sysVSharedMemory.deleteAll(); sysVSharedMemory = null; }
        xServer = null;
    }
}
