package com.pocketbros.input;

/**
 * Pure-Java mapper from Android view coordinates (e.g. Samsung S26 Ultra 3120x1440)
 * into X11 guest screen coordinates (e.g. 1600x720) accounting for aspect-fit letterboxing.
 */
public final class TouchCoordinateTransform {

    private TouchCoordinateTransform() {}

    public static int[] mapToX11(float viewX, float viewY,
                                 int viewW, int viewH,
                                 int x11W, int x11H) {
        if (viewW <= 0 || viewH <= 0 || x11W <= 0 || x11H <= 0) {
            return new int[]{0, 0};
        }
        float aspect = Math.min((float) viewW / x11W, (float) viewH / x11H);
        float contentW = x11W * aspect;
        float contentH = x11H * aspect;
        float offsetX = (viewW - contentW) * 0.5f;
        float offsetY = (viewH - contentH) * 0.5f;

        float nx = (viewX - offsetX) / contentW;
        float ny = (viewY - offsetY) / contentH;
        int rx = Math.round(nx * x11W);
        int ry = Math.round(ny * x11H);
        rx = Math.max(0, Math.min(x11W - 1, rx));
        ry = Math.max(0, Math.min(x11H - 1, ry));
        return new int[]{rx, ry};
    }

    public static float[] getContentRect(int viewW, int viewH, int x11W, int x11H) {
        if (viewW <= 0 || viewH <= 0 || x11W <= 0 || x11H <= 0) {
            return new float[]{0, 0, viewW, viewH};
        }
        float aspect = Math.min((float) viewW / x11W, (float) viewH / x11H);
        float contentW = x11W * aspect;
        float contentH = x11H * aspect;
        float offsetX = (viewW - contentW) * 0.5f;
        float offsetY = (viewH - contentH) * 0.5f;
        return new float[]{offsetX, offsetY, contentW, contentH};
    }
}
