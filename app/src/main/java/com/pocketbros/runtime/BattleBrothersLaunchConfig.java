package com.pocketbros.runtime;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java builder for Battle Brothers' Bionic Wine ARM64EC + FEXCore + Mesa Zink + Turnip
 * environment variables and command line. Kept Android-free so unit tests verify every key.
 */
public final class BattleBrothersLaunchConfig {

    public final int screenWidth;
    public final int screenHeight;
    public final String imageFsDir;
    public final String wineDir;
    public final String gameDir;
    public final String savesDir;
    public final String sysvShmSocketPath;
    public final String driverMode;
    public final String fexPreset;
    public final boolean flagGl30;
    public final boolean flagNoHwCursor;
    public final boolean flagNoSound;
    public final String extraEnvVars;
    public final String wrapperIcdPath;
    public final String adrenoToolsHooksPath;
    public final String turnipV27Dir;
    public final String turnipV27LibName;

    public BattleBrothersLaunchConfig(Builder b) {
        this.screenWidth = b.screenWidth;
        this.screenHeight = b.screenHeight;
        this.imageFsDir = b.imageFsDir;
        this.wineDir = b.wineDir;
        this.gameDir = b.gameDir;
        this.savesDir = b.savesDir;
        this.sysvShmSocketPath = b.sysvShmSocketPath;
        this.driverMode = b.driverMode;
        this.fexPreset = b.fexPreset;
        this.flagGl30 = b.flagGl30;
        this.flagNoHwCursor = b.flagNoHwCursor;
        this.flagNoSound = b.flagNoSound;
        this.extraEnvVars = b.extraEnvVars;
        this.wrapperIcdPath = b.wrapperIcdPath;
        this.adrenoToolsHooksPath = b.adrenoToolsHooksPath;
        this.turnipV27Dir = b.turnipV27Dir;
        this.turnipV27LibName = b.turnipV27LibName;
    }

    public Map<String, String> buildEnv() {
        Map<String, String> env = new LinkedHashMap<>();
        String home = imageFsDir + "/home/xuser";
        String usr = imageFsDir + "/usr";
        String wineBin = wineDir + "/bin";
        String winePrefix = home + "/.wine";

        env.put("HOME", home);
        env.put("USER", "xuser");
        env.put("TMPDIR", usr + "/tmp");
        env.put("DISPLAY", ":0");
        env.put("PREFIX", usr);
        env.put("WINEPREFIX", winePrefix);
        env.put("PATH", wineBin + ":" + usr + "/bin:/system/bin");
        env.put("LD_LIBRARY_PATH", usr + "/lib:" + wineDir + "/lib/wine/aarch64-unix:" + wineDir + "/lib:/system/lib64");
        env.put("WINEDLLPATH", wineDir + "/lib/wine/aarch64-windows:" + wineDir + "/lib/wine/i386-windows:" + wineDir + "/lib/wine");
        env.put("WINELOADER", wineBin + "/wine");
        env.put("WINESERVER", wineBin + "/wineserver");
        env.put("XDG_DATA_DIRS", usr + "/share");
        env.put("XDG_CONFIG_DIRS", usr + "/etc/xdg");
        env.put("FONTCONFIG_PATH", usr + "/etc/fonts");
        env.put("ANDROID_SYSVSHM_SERVER", sysvShmSocketPath);

        // ALSA -> Oboe/AAudio direct bridge for irrKlang.dll
        env.put("ALSA_CONFIG_PATH", usr + "/share/alsa/alsa.conf:" + usr + "/etc/alsa/conf.d/android_alsa.conf");
        env.put("ALSA_PLUGIN_DIR", usr + "/lib/alsa-lib");

        // OpenGL 3.3 Compat via Mesa Zink -> Vulkan (Battle Brothers requires GL 2.1/3.0+ compat)
        env.put("MESA_GL_VERSION_OVERRIDE", "3.3COMPAT");
        env.put("MESA_GLSL_VERSION_OVERRIDE", "330");
        env.put("MESA_LOADER_DRIVER_OVERRIDE", "zink");
        env.put("ZINK_DESCRIPTORS", "lazy");
        env.put("ZINK_DEBUG", "compact");
        env.put("MESA_NO_ERROR", "1");
        env.put("MESA_SHADER_CACHE_DIR", usr + "/tmp/mesa_cache");
        env.put("MESA_VK_WSI_PRESENT_MODE", "fifo");

        // Vulkan driver selection via libvulkan_wrapper.so + AdrenoTools so Mesa Zink gets X11 XCB/DRI3/Present WSI
        if (wrapperIcdPath != null && !wrapperIcdPath.isEmpty()) {
            env.put("VK_ICD_FILENAMES", wrapperIcdPath);
        }
        String hooksPath = (adrenoToolsHooksPath != null && !adrenoToolsHooksPath.isEmpty())
                ? adrenoToolsHooksPath : (usr + "/lib");
        env.put("ADRENOTOOLS_HOOKS_PATH", hooksPath);
        env.put("ADRENOTOOLS_REDIRECT_DIR", usr + "/tmp/");
        env.put("WRAPPER_VK_VERSION", "1.3.289");
        if (PocketBrosSettings.DRIVER_TURNIP_840.equals(driverMode)) {
            env.put("ADRENOTOOLS_DRIVER_PATH", usr + "/lib/");
            env.put("ADRENOTOOLS_DRIVER_NAME", RuntimeManifest.BUNDLED_TURNIP_840_NAME);
            env.put("TU_DEBUG", "noconform");
        } else if (PocketBrosSettings.DRIVER_TURNIP_V27.equals(driverMode)
                && turnipV27Dir != null && turnipV27LibName != null) {
            env.put("ADRENOTOOLS_DRIVER_PATH", turnipV27Dir.endsWith("/") ? turnipV27Dir : turnipV27Dir + "/");
            env.put("ADRENOTOOLS_DRIVER_NAME", turnipV27LibName);
            env.put("TU_DEBUG", "noconform");
        }
        // SYSTEM_VULKAN leaves ADRENOTOOLS_DRIVER_PATH/NAME unset so libvulkan_wrapper.so uses system Qualcomm Vulkan.

        // FEXCore WoW64 emulation (32-bit BattleBrothers.exe on ARMv9 64-bit-only S26 Ultra)
        env.put("HODLL", "libwow64fex.dll");
        env.put("FEX_TSOENABLED", "1");
        env.put("FEX_VECTORTSOENABLED", "0");
        env.put("FEX_HALFBARRIERTSOENABLED", "1");
        env.put("FEX_MEMCPYSETTSOENABLED", "0");
        env.put("FEX_SMALLTSCSCALE", "1");
        env.put("FEX_VOLATILEMETADATA", "1");
        if (PocketBrosSettings.FEX_PERFORMANCE.equals(fexPreset)) {
            env.put("FEX_MULTIBLOCK", "1");
            env.put("FEX_MAXINST", "8000");
            env.put("FEX_SMCCHECKS", "none");
            env.put("FEX_X87REDUCEDPRECISION", "1");
        } else if (PocketBrosSettings.FEX_COMPATIBILITY.equals(fexPreset)) {
            env.put("FEX_MULTIBLOCK", "0");
            env.put("FEX_MAXINST", "2000");
            env.put("FEX_SMCCHECKS", "full");
            env.put("FEX_X87REDUCEDPRECISION", "0");
        } else {
            // BALANCED (default)
            env.put("FEX_MULTIBLOCK", "1");
            env.put("FEX_MAXINST", "5000");
            env.put("FEX_SMCCHECKS", "mtrack");
            env.put("FEX_X87REDUCEDPRECISION", "0");
        }

        // Wine stability & overrides for VC++ 2015 / Battle Brothers
        env.put("WINEESYNC", "1");
        env.put("WINE_X11FORCEGLX", "1");
        env.put("WINE_NO_DUPLICATE_EXPLORER", "1");
        env.put("WINE_DISABLE_FULLSCREEN_HACK", "1");
        env.put("WINEDLLOVERRIDES", "msvcp140,vcruntime140,ucrtbase=n,b;winemenubuilder.exe=d;nsiproxy.sys=d");
        env.put("WINEDEBUG", "-all,err+all");

        // User extra KEY=VALUE overrides (space or newline separated)
        if (extraEnvVars != null && !extraEnvVars.trim().isEmpty()) {
            String[] tokens = extraEnvVars.trim().split("\\s+");
            for (String tok : tokens) {
                int eq = tok.indexOf('=');
                if (eq > 0) {
                    String k = tok.substring(0, eq).trim();
                    String v = tok.substring(eq + 1).trim();
                    if (!k.isEmpty()) env.put(k, v);
                }
            }
        }

        return env;
    }

    public List<String> buildCommand() {
        List<String> cmd = new ArrayList<>();
        cmd.add(wineDir + "/bin/wine");
        cmd.add("explorer");
        cmd.add("/desktop=shell," + screenWidth + "x" + screenHeight);
        cmd.add("D:\\win32\\BattleBrothers.exe");
        if (flagGl30) cmd.add("-gl30");
        if (flagNoHwCursor) cmd.add("-nohwcursor");
        if (flagNoSound) cmd.add("-nosound");
        return cmd;
    }

    public static final class Builder {
        private int screenWidth = 1600;
        private int screenHeight = 720;
        private String imageFsDir = "/data/user/0/com.pocketbros/files/imagefs";
        private String wineDir = "/data/user/0/com.pocketbros/files/imagefs/opt/proton-11.0-3-arm64ec";
        private String gameDir = "/data/user/0/com.pocketbros/files/game";
        private String savesDir = "/data/user/0/com.pocketbros/files/saves";
        private String sysvShmSocketPath = "/data/user/0/com.pocketbros/files/imagefs/usr/tmp/.sysvshm/SM0";
        private String driverMode = PocketBrosSettings.DRIVER_TURNIP_840;
        private String fexPreset = PocketBrosSettings.FEX_BALANCED;
        private boolean flagGl30 = true;
        private boolean flagNoHwCursor = true;
        private boolean flagNoSound = false;
        private String extraEnvVars = "";
        private String wrapperIcdPath;
        private String adrenoToolsHooksPath;
        private String turnipV27Dir;
        private String turnipV27LibName;

        public Builder screenSize(int w, int h) { this.screenWidth = w; this.screenHeight = h; return this; }
        public Builder imageFsDir(String s) { this.imageFsDir = s; return this; }
        public Builder wineDir(String s) { this.wineDir = s; return this; }
        public Builder gameDir(String s) { this.gameDir = s; return this; }
        public Builder savesDir(String s) { this.savesDir = s; return this; }
        public Builder sysvShmSocketPath(String s) { this.sysvShmSocketPath = s; return this; }
        public Builder driverMode(String s) { this.driverMode = s; return this; }
        public Builder fexPreset(String s) { this.fexPreset = s; return this; }
        public Builder flagGl30(boolean b) { this.flagGl30 = b; return this; }
        public Builder flagNoHwCursor(boolean b) { this.flagNoHwCursor = b; return this; }
        public Builder flagNoSound(boolean b) { this.flagNoSound = b; return this; }
        public Builder extraEnvVars(String s) { this.extraEnvVars = s; return this; }
        public Builder wrapperIcdPath(String s) { this.wrapperIcdPath = s; return this; }
        public Builder adrenoToolsHooksPath(String s) { this.adrenoToolsHooksPath = s; return this; }
        public Builder turnipV27Dir(String s) { this.turnipV27Dir = s; return this; }
        public Builder turnipV27LibName(String s) { this.turnipV27LibName = s; return this; }

        public BattleBrothersLaunchConfig build() {
            return new BattleBrothersLaunchConfig(this);
        }
    }
}
