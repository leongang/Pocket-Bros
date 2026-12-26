package com.pocketbros.runtime;

import android.content.Context;
import android.content.SharedPreferences;

public final class PocketBrosSettings {

    private static final String PREFS_NAME = "pocketbros_prefs";

    public static final String RES_1600_720 = "1600x720";
    public static final String RES_1280_720 = "1280x720";
    public static final String RES_1920_864 = "1920x864";
    public static final String RES_1440_720 = "1440x720";

    public static final String DRIVER_TURNIP_840 = "TURNIP_840_BUNDLED";
    public static final String DRIVER_TURNIP_V27 = "TURNIP_V27_GN2";
    public static final String DRIVER_SYSTEM = "SYSTEM_VULKAN";

    public static final String FEX_BALANCED = "BALANCED";
    public static final String FEX_PERFORMANCE = "PERFORMANCE";
    public static final String FEX_COMPATIBILITY = "COMPATIBILITY";

    public static final int FPS_OVERLAY_OFF = 0;
    public static final int FPS_OVERLAY_FPS = 1;
    public static final int FPS_OVERLAY_FULL = 2;

    private final SharedPreferences prefs;

    public PocketBrosSettings(Context ctx) {
        this.prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public String getResolution() {
        return prefs.getString("resolution", RES_1600_720);
    }

    public void setResolution(String res) {
        prefs.edit().putString("resolution", res).apply();
    }

    public int getScreenWidth() {
        String r = getResolution();
        int x = r.indexOf('x');
        return x > 0 ? Integer.parseInt(r.substring(0, x)) : 1600;
    }

    public int getScreenHeight() {
        String r = getResolution();
        int x = r.indexOf('x');
        return x > 0 ? Integer.parseInt(r.substring(x + 1)) : 720;
    }

    public String getDriver() {
        return prefs.getString("driver", DRIVER_TURNIP_840);
    }

    public void setDriver(String driver) {
        prefs.edit().putString("driver", driver).apply();
    }

    public String getFexPreset() {
        return prefs.getString("fex_preset", FEX_BALANCED);
    }

    public void setFexPreset(String preset) {
        prefs.edit().putString("fex_preset", preset).apply();
    }

    public boolean isGl30Enabled() {
        return prefs.getBoolean("flag_gl30", true);
    }

    public void setGl30Enabled(boolean enabled) {
        prefs.edit().putBoolean("flag_gl30", enabled).apply();
    }

    public boolean isNoHwCursor() {
        return prefs.getBoolean("flag_nohwcursor", true);
    }

    public void setNoHwCursor(boolean enabled) {
        prefs.edit().putBoolean("flag_nohwcursor", enabled).apply();
    }

    public boolean isNoSound() {
        return prefs.getBoolean("flag_nosound", false);
    }

    public void setNoSound(boolean enabled) {
        prefs.edit().putBoolean("flag_nosound", enabled).apply();
    }

    public int getLongPressMs() {
        return prefs.getInt("long_press_ms", 320);
    }

    public void setLongPressMs(int ms) {
        prefs.edit().putInt("long_press_ms", ms).apply();
    }

    public boolean isDragPanEnabled() {
        return prefs.getBoolean("drag_pan", true);
    }

    public void setDragPanEnabled(boolean enabled) {
        prefs.edit().putBoolean("drag_pan", enabled).apply();
    }

    public boolean isHapticEnabled() {
        return prefs.getBoolean("haptic", true);
    }

    public void setHapticEnabled(boolean enabled) {
        prefs.edit().putBoolean("haptic", enabled).apply();
    }

    public boolean isStylusHoverEnabled() {
        return prefs.getBoolean("stylus_hover", true);
    }

    public void setStylusHoverEnabled(boolean enabled) {
        prefs.edit().putBoolean("stylus_hover", enabled).apply();
    }

    public int getFpsOverlayMode() {
        return prefs.getInt("fps_overlay_mode", FPS_OVERLAY_FPS);
    }

    public void setFpsOverlayMode(int mode) {
        prefs.edit().putInt("fps_overlay_mode", mode).apply();
    }

    public boolean isMobileUiModEnabled() {
        return prefs.getBoolean("mobile_ui_mod", false);
    }

    public void setMobileUiModEnabled(boolean enabled) {
        prefs.edit().putBoolean("mobile_ui_mod", enabled).apply();
    }

    public String getControlsJson() {
        return prefs.getString("controls_json", null);
    }

    public void setControlsJson(String json) {
        prefs.edit().putString("controls_json", json).apply();
    }

    public String getExtraEnvVars() {
        return prefs.getString("extra_env", "");
    }

    public void setExtraEnvVars(String extraEnv) {
        prefs.edit().putString("extra_env", extraEnv == null ? "" : extraEnv.trim()).apply();
    }
}
