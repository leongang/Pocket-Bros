package com.pocketbros.runtime;

import java.util.Arrays;
import java.util.List;

/**
 * Pinned, GitHub-hosted runtime components for Pocket Bros (Bionic Wine ARM64EC + FEXCore +
 * Mesa Zink + Adreno 840 Turnip + ALSA).
 */
public final class RuntimeManifest {

    public static final String RUNTIME_VERSION = "2026.12-r1";

    public static final class Artifact {
        public final String id;
        public final String fileName;
        public final String url;
        public final String displayName;
        public final long approxBytes;
        public final boolean optional;

        public Artifact(String id, String fileName, String url, String displayName, long approxBytes, boolean optional) {
            this.id = id;
            this.fileName = fileName;
            this.url = url;
            this.displayName = displayName;
            this.approxBytes = approxBytes;
            this.optional = optional;
        }
    }

    public static final String IMAGEFS_ENTRY_NAME = "assets/imagefs.txz";
    public static final String IMAGEFS_CACHE_NAME = "imagefs.txz";
    public static final String IMAGEFS_SOURCE_APK_PRIMARY =
            "https://github.com/coffincolors/winlator/releases/download/cmod_v13.1/Winlator-Cmod-v13.1.1.apk";

    public static final String BUNDLED_TURNIP_840_ASSET = "drivers/libvulkan_freedreno_840.so";
    public static final String BUNDLED_TURNIP_840_NAME = "libvulkan_freedreno_840.so";

    public static final Artifact PROTON_ARM64EC = new Artifact(
            "proton",
            "proton-11.0-3-arm64ec.wcp",
            "https://github.com/GameNative/proton-wine/releases/download/proton-11.0-3-20261226/proton-11.0-3-arm64ec.wcp",
            "Proton 11.0-3 ARM64EC",
            118_642_731L,
            false
    );

    public static final Artifact FEXCORE = new Artifact(
            "fexcore",
            "FEXCore-2611-gn-14.wcp",
            "https://github.com/GameNative/FEX/releases/download/gn-14/FEXCore-2611-gn-14.wcp",
            "FEXCore 2611 (x86/WoW64)",
            1_829_000L,
            false
    );

    public static final Artifact TURNIP_V27 = new Artifact(
            "turnip_v27",
            "Turnip_v27.0.0-GN2.zip",
            "https://github.com/GameNative/mesa-turnip/releases/download/v27.0.0-gn2/Turnip_v27.0.0-GN2.zip",
            "Turnip v27.0.0-GN2 (Adreno)",
            2_787_233L,
            true
    );

    public static final Artifact OPENGL_ZINK = new Artifact(
            "opengl_zink",
            "opengl_zink.tzst",
            "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/graphics_driver/opengl_zink.tzst",
            "Mesa Zink (OpenGL → Vulkan)",
            17_499_538L,
            false
    );

    public static final Artifact WRAPPER = new Artifact(
            "wrapper",
            "wrapper.tzst",
            "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/graphics_driver/wrapper.tzst",
            "Vulkan Graphics Wrapper",
            679_087L,
            false
    );

    public static final Artifact EXTRA_LIBS = new Artifact(
            "extra_libs",
            "extra_libs.tzst",
            "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/graphics_driver/extra_libs.tzst",
            "Bionic Extra Libs",
            5_182_372L,
            false
    );

    public static final Artifact ALSA = new Artifact(
            "alsa",
            "alsa.tzst",
            "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/alsa.tzst",
            "ALSA Audio Bridge",
            733_182L,
            false
    );

    public static final Artifact PREFIX_COMMON = new Artifact(
            "prefix_common",
            "container_pattern_common.tzst",
            "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/container_pattern_common.tzst",
            "Wine Prefix Common Files",
            40_450_609L,
            false
    );

    public static final List<Artifact> REQUIRED_ARTIFACTS = Arrays.asList(
            OPENGL_ZINK,
            WRAPPER,
            EXTRA_LIBS,
            ALSA,
            FEXCORE,
            PREFIX_COMMON,
            PROTON_ARM64EC,
            TURNIP_V27
    );

    private RuntimeManifest() {}
}
