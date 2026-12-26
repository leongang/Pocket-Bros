package com.pocketbros;

import com.pocketbros.runtime.BattleBrothersLaunchConfig;
import com.pocketbros.runtime.PocketBrosSettings;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BattleBrothersLaunchConfigTest {

    @Test
    public void buildsDefaultS26UltraEnvAndCommand() {
        BattleBrothersLaunchConfig cfg = new BattleBrothersLaunchConfig.Builder()
                .screenSize(1600, 720)
                .driverMode(PocketBrosSettings.DRIVER_TURNIP_840)
                .wrapperIcdPath("/img/usr/share/vulkan/icd.d/wrapper_icd.aarch64.json")
                .adrenoToolsHooksPath("/data/user/0/com.pocketbros/files/imagefs/usr/lib")
                .fexPreset(PocketBrosSettings.FEX_BALANCED)
                .flagGl30(true)
                .flagNoHwCursor(true)
                .flagNoSound(false)
                .build();

        Map<String, String> env = cfg.buildEnv();
        assertEquals("3.3COMPAT", env.get("MESA_GL_VERSION_OVERRIDE"));
        assertEquals("zink", env.get("MESA_LOADER_DRIVER_OVERRIDE"));
        assertEquals("compact", env.get("ZINK_DEBUG"));
        assertNull(env.get("GALLIUM_DRIVER"));
        assertNull(env.get("LIBGL_DEBUG"));
        assertEquals("-all,err+all", env.get("WINEDEBUG"));
        assertEquals("libwow64fex.dll", env.get("HODLL"));
        assertTrue(env.get("WINEDLLPATH").contains("aarch64-windows"));
        assertTrue(env.get("WINEDLLPATH").contains("i386-windows"));
        assertTrue(env.get("WINELOADER").endsWith("/bin/wine"));
        assertTrue(env.get("WINESERVER").endsWith("/bin/wineserver"));
        assertEquals("/img/usr/share/vulkan/icd.d/wrapper_icd.aarch64.json", env.get("VK_ICD_FILENAMES"));
        assertEquals("libvulkan_freedreno_840.so", env.get("ADRENOTOOLS_DRIVER_NAME"));
        assertTrue(env.get("ADRENOTOOLS_HOOKS_PATH").endsWith("/usr/lib"));
        assertEquals("mtrack", env.get("FEX_SMCCHECKS"));
        assertTrue(env.get("WINEDLLOVERRIDES").contains("msvcp140"));
        assertTrue(env.get("WINEDLLOVERRIDES").contains("nsiproxy.sys=d"));
        assertTrue(env.get("ALSA_CONFIG_PATH").contains("android_alsa.conf"));
        assertTrue(env.get("ANDROID_SYSVSHM_SERVER").contains("/usr/tmp/.sysvshm/SM0"));

        List<String> cmd = cfg.buildCommand();
        assertTrue(cmd.contains("/desktop=shell,1600x720"));
        assertTrue(cmd.contains("D:\\win32\\BattleBrothers.exe"));
        assertTrue(cmd.contains("-gl30"));
        assertTrue(cmd.contains("-nohwcursor"));
        assertFalse(cmd.contains("-nosound"));
    }

    @Test
    public void systemVulkanLeavesAdrenoToolsDriverUnset() {
        BattleBrothersLaunchConfig cfg = new BattleBrothersLaunchConfig.Builder()
                .driverMode(PocketBrosSettings.DRIVER_SYSTEM)
                .wrapperIcdPath("/img/usr/share/vulkan/icd.d/wrapper_icd.aarch64.json")
                .fexPreset(PocketBrosSettings.FEX_PERFORMANCE)
                .build();
        Map<String, String> env = cfg.buildEnv();
        assertEquals("/img/usr/share/vulkan/icd.d/wrapper_icd.aarch64.json", env.get("VK_ICD_FILENAMES"));
        assertNull(env.get("ADRENOTOOLS_DRIVER_NAME"));
        assertNull(env.get("ADRENOTOOLS_DRIVER_PATH"));
        assertEquals("none", env.get("FEX_SMCCHECKS"));
    }
}
