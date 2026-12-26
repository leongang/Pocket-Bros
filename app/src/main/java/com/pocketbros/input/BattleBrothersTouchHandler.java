package com.pocketbros.input;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.pocketbros.xserver.Pointer;
import com.pocketbros.xserver.XKeycode;
import com.pocketbros.xserver.XServer;

/**
 * Translates touch and Samsung S-Pen events into Battle Brothers-friendly X11 actions:
 * - S-Pen hover -> cursor move (instant tooltips & hit chances!)
 * - S-Pen tip tap -> Left click; tip tap with barrel button -> Right click
 * - Single tap -> Left click
 * - Long-press (320ms) OR 2-finger tap -> Right click (move / attack / equip / use item)
 * - 1-finger drag -> Camera pan (WASD keys when Hover-Inspect is OFF, cursor move when ON)
 * - 2-finger pinch -> Mouse wheel zoom in/out
 */
public final class BattleBrothersTouchHandler {

    public interface LongPressRingListener {
        void onRingUpdate(boolean visible, float x, float y, float progress);
    }

    private final XServer xServer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int touchSlop;
    private final Haptics haptics;
    private int longPressMs = 320;
    private boolean dragPanEnabled = true;
    private boolean stylusHoverEnabled = true;
    private boolean hoverInspectMode = false;
    private LongPressRingListener ringListener;

    private int viewW = 1, viewH = 1;
    private float downX, downY, lastX, lastY;
    private boolean isDragging;
    private boolean isPinching;
    private boolean rightClickFired;
    private boolean stylusRightClick;
    private float lastPinchDist;
    private float pinchAccum;
    private long twoFingerDownTime;
    private boolean twoFingerMoved;

    // Track active WASD pan keys so we always release cleanly
    private boolean panLeft, panRight, panUp, panDown;
    private static final long PAN_IDLE_RELEASE_MS = 90L;
    private final Runnable panIdleRelease = this::releaseAllPanKeys;

    private long longPressStartMs;
    private final Runnable ringTick = new Runnable() {
        @Override
        public void run() {
            if (isDragging || isPinching || rightClickFired || hoverInspectMode) {
                hideRing();
                return;
            }
            long elapsed = android.os.SystemClock.uptimeMillis() - longPressStartMs;
            float prog = Math.min(1f, elapsed / (float) Math.max(120, longPressMs));
            if (ringListener != null && elapsed > 80) {
                ringListener.onRingUpdate(true, downX, downY, prog);
            }
            if (elapsed >= longPressMs) {
                rightClickFired = true;
                hideRing();
                vibrate(18);
                int[] p = map(downX, downY);
                clickAt(p[0], p[1], Pointer.Button.BUTTON_RIGHT);
            } else {
                handler.postDelayed(this, 16);
            }
        }
    };

    public BattleBrothersTouchHandler(Context ctx, XServer xServer) {
        this.xServer = xServer;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        this.haptics = new Haptics(ctx);
    }

    public void setViewportSize(int w, int h) {
        this.viewW = Math.max(1, w);
        this.viewH = Math.max(1, h);
    }

    public void setLongPressMs(int ms) { this.longPressMs = Math.max(150, Math.min(800, ms)); }
    public void setDragPanEnabled(boolean b) { this.dragPanEnabled = b; }
    public void setHapticEnabled(boolean b) { this.haptics.setEnabled(b); }
    public void setStylusHoverEnabled(boolean b) { this.stylusHoverEnabled = b; }
    public void setHoverInspectMode(boolean b) {
        this.hoverInspectMode = b;
        if (b) releaseAllPanKeys();
    }
    public boolean isHoverInspectMode() { return hoverInspectMode; }
    public void setRingListener(LongPressRingListener l) { this.ringListener = l; }

    public boolean onHoverEvent(MotionEvent event) {
        if (!stylusHoverEnabled || xServer == null) return false;
        int tool = event.getToolType(0);
        if (tool != MotionEvent.TOOL_TYPE_STYLUS && tool != MotionEvent.TOOL_TYPE_ERASER
                && tool != MotionEvent.TOOL_TYPE_MOUSE) {
            return false;
        }
        int[] p = map(event.getX(), event.getY());
        xServer.injectPointerMove(p[0], p[1]);
        return true;
    }

    public boolean onTouchEvent(MotionEvent event) {
        if (xServer == null) return false;
        int action = event.getActionMasked();
        int tool = event.getToolType(0);

        // Native Samsung S-Pen path
        if (tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER) {
            return handleStylusTouch(event);
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = event.getX();
                downY = lastY = event.getY();
                isDragging = false;
                isPinching = false;
                rightClickFired = false;
                if (hoverInspectMode) {
                    int[] p = map(downX, downY);
                    xServer.injectPointerMove(p[0], p[1]);
                } else {
                    longPressStartMs = android.os.SystemClock.uptimeMillis();
                    handler.removeCallbacks(ringTick);
                    handler.postDelayed(ringTick, 85);
                }
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                handler.removeCallbacks(ringTick);
                hideRing();
                releaseAllPanKeys();
                if (event.getPointerCount() == 2) {
                    isPinching = true;
                    isDragging = true;
                    twoFingerDownTime = android.os.SystemClock.uptimeMillis();
                    twoFingerMoved = false;
                    lastPinchDist = pinchDistance(event);
                    pinchAccum = 0f;
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isPinching && event.getPointerCount() >= 2) {
                    float dist = pinchDistance(event);
                    float delta = dist - lastPinchDist;
                    if (Math.abs(delta) > touchSlop * 0.5f) {
                        twoFingerMoved = true;
                    }
                    lastPinchDist = dist;
                    pinchAccum += delta;
                    float threshold = Math.max(24f, viewH * 0.045f);
                    while (pinchAccum >= threshold) {
                        pinchAccum -= threshold;
                        scrollWheel(Pointer.Button.BUTTON_SCROLL_UP);
                    }
                    while (pinchAccum <= -threshold) {
                        pinchAccum += threshold;
                        scrollWheel(Pointer.Button.BUTTON_SCROLL_DOWN);
                    }
                    return true;
                }

                float mx = event.getX();
                float my = event.getY();
                float totalDx = mx - downX;
                float totalDy = my - downY;

                if (hoverInspectMode) {
                    int[] p = map(mx, my);
                    xServer.injectPointerMove(p[0], p[1]);
                    return true;
                }

                if (!isDragging && (Math.hypot(totalDx, totalDy) > touchSlop)) {
                    isDragging = true;
                    handler.removeCallbacks(ringTick);
                    hideRing();
                }

                if (isDragging && !rightClickFired && dragPanEnabled) {
                    float dx = mx - lastX;
                    float dy = my - lastY;
                    updatePanKeys(dx, dy);
                }
                lastX = mx;
                lastY = my;
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (isPinching && event.getPointerCount() == 2) {
                    long dur = android.os.SystemClock.uptimeMillis() - twoFingerDownTime;
                    if (!twoFingerMoved && dur < 260) {
                        // Two-finger tap -> Right click at midpoint
                        float midX = (event.getX(0) + event.getX(1)) * 0.5f;
                        float midY = (event.getY(0) + event.getY(1)) * 0.5f;
                        int[] p = map(midX, midY);
                        vibrate(14);
                        clickAt(p[0], p[1], Pointer.Button.BUTTON_RIGHT);
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(ringTick);
                hideRing();
                releaseAllPanKeys();
                if (!isDragging && !isPinching && !rightClickFired) {
                    int[] p = map(event.getX(), event.getY());
                    vibrate(8);
                    clickAt(p[0], p[1], Pointer.Button.BUTTON_LEFT);
                }
                isDragging = false;
                isPinching = false;
                return true;

            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(ringTick);
                hideRing();
                releaseAllPanKeys();
                isDragging = false;
                isPinching = false;
                return true;
        }
        return false;
    }

    private boolean handleStylusTouch(MotionEvent event) {
        int action = event.getActionMasked();
        int[] p = map(event.getX(), event.getY());
        xServer.injectPointerMove(p[0], p[1]);
        boolean barrel = (event.getButtonState() & MotionEvent.BUTTON_STYLUS_PRIMARY) != 0;
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                stylusRightClick = barrel;
                vibrate(barrel ? 14 : 6);
                xServer.injectPointerButtonPress(stylusRightClick
                        ? Pointer.Button.BUTTON_RIGHT : Pointer.Button.BUTTON_LEFT);
                return true;
            case MotionEvent.ACTION_MOVE:
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                xServer.injectPointerButtonRelease(stylusRightClick
                        ? Pointer.Button.BUTTON_RIGHT : Pointer.Button.BUTTON_LEFT);
                stylusRightClick = false;
                return true;
        }
        return true;
    }

    private void updatePanKeys(float dx, float dy) {
        // Dragging finger right pans camera left (maps natural mobile drag to Battle Brothers WASD)
        boolean wantLeft = dx > 1.5f;
        boolean wantRight = dx < -1.5f;
        boolean wantUp = dy > 1.5f;
        boolean wantDown = dy < -1.5f;
        setKey(XKeycode.KEY_A, panLeft, wantLeft); panLeft = wantLeft;
        setKey(XKeycode.KEY_D, panRight, wantRight); panRight = wantRight;
        setKey(XKeycode.KEY_W, panUp, wantUp); panUp = wantUp;
        setKey(XKeycode.KEY_S, panDown, wantDown); panDown = wantDown;
        handler.removeCallbacks(panIdleRelease);
        if (wantLeft || wantRight || wantUp || wantDown) {
            handler.postDelayed(panIdleRelease, PAN_IDLE_RELEASE_MS);
        }
    }

    private void releaseAllPanKeys() {
        handler.removeCallbacks(panIdleRelease);
        setKey(XKeycode.KEY_A, panLeft, false); panLeft = false;
        setKey(XKeycode.KEY_D, panRight, false); panRight = false;
        setKey(XKeycode.KEY_W, panUp, false); panUp = false;
        setKey(XKeycode.KEY_S, panDown, false); panDown = false;
    }

    private void setKey(XKeycode key, boolean prev, boolean next) {
        if (prev == next) return;
        if (next) xServer.injectKeyPress(key);
        else xServer.injectKeyRelease(key);
    }

    private void clickAt(int x, int y, Pointer.Button btn) {
        xServer.injectPointerMove(x, y);
        xServer.injectPointerButtonPress(btn);
        handler.postDelayed(() -> {
            if (xServer != null) xServer.injectPointerButtonRelease(btn);
        }, 35);
    }

    private void scrollWheel(Pointer.Button dir) {
        xServer.injectPointerButtonPress(dir);
        handler.postDelayed(() -> {
            if (xServer != null) xServer.injectPointerButtonRelease(dir);
        }, 20);
    }

    private int[] map(float vx, float vy) {
        return TouchCoordinateTransform.mapToX11(vx, vy, viewW, viewH,
                xServer.screenInfo.width, xServer.screenInfo.height);
    }

    private static float pinchDistance(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    private void hideRing() {
        if (ringListener != null) ringListener.onRingUpdate(false, 0, 0, 0);
    }

    private void vibrate(long ms) {
        haptics.vibrate(ms);
    }

    public void release() {
        handler.removeCallbacks(ringTick);
        handler.removeCallbacks(panIdleRelease);
        releaseAllPanKeys();
    }
}
