package com.pocketbros.input;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.pocketbros.runtime.PocketBrosSettings;
import com.pocketbros.xserver.Pointer;
import com.pocketbros.xserver.XKeycode;
import com.pocketbros.xserver.XServer;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * RimDroid-style transparent overlay hosting Battle Brothers touch buttons, right-click ring
 * feedback, and edit-mode drag/snap support. Unhandled touches pass through to the game surface.
 */
public class InputControlsView extends View {

    public interface ActionCallback {
        void onToggleHoverMode(boolean enabled);
        void onShowKeyboard();
        void onElementSelected(ControlElement el);
    }

    private static final Gson GSON = new Gson();
    private final List<ControlElement> elements = new ArrayList<>();
    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Haptics haptics;
    private XServer xServer;
    private ActionCallback callback;
    private boolean editMode = false;
    private boolean controlsHidden = false;
    private boolean snapToGrid = true;
    private ControlElement selected;
    private ControlElement dragging;

    // Long-press right-click indicator ring
    private boolean ringVisible;
    private float ringX, ringY, ringProgress;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint();
    private final Paint ringBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringFgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();

    public InputControlsView(Context context) {
        this(context, null);
    }

    public InputControlsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        textPaint.setColor(0xFFF3E6C8);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.5f * density);
        gridPaint.setColor(0x28E0B45A);
        gridPaint.setStrokeWidth(1f);
        ringBgPaint.setStyle(Paint.Style.STROKE);
        ringBgPaint.setStrokeWidth(3.5f * density);
        ringBgPaint.setColor(0x55FFFFFF);
        ringFgPaint.setStyle(Paint.Style.STROKE);
        ringFgPaint.setStrokeWidth(3.5f * density);
        ringFgPaint.setColor(0xFFD9A441);
        ringFgPaint.setStrokeCap(Paint.Cap.ROUND);
        haptics = new Haptics(context);
        loadLayout(context);
    }

    public void setXServer(XServer xServer) { this.xServer = xServer; }
    public void setActionCallback(ActionCallback cb) { this.callback = cb; }
    public void setEditMode(boolean edit) { this.editMode = edit; invalidate(); }
    public void setHapticEnabled(boolean b) { this.haptics.setEnabled(b); }
    public void setSnapToGrid(boolean b) { this.snapToGrid = b; invalidate(); }
    public List<ControlElement> getElements() { return elements; }

    public void updateLongPressRing(boolean visible, float x, float y, float progress) {
        this.ringVisible = visible;
        this.ringX = x;
        this.ringY = y;
        this.ringProgress = progress;
        invalidate();
    }

    public void loadLayout(Context ctx) {
        PocketBrosSettings settings = new PocketBrosSettings(ctx);
        String json = settings.getControlsJson();
        if (json == null || json.isEmpty()) {
            json = readDefaultAsset(ctx);
        }
        elements.clear();
        try {
            List<ControlElement> parsed = GSON.fromJson(json, new TypeToken<List<ControlElement>>() {}.getType());
            if (parsed != null) elements.addAll(parsed);
        } catch (Exception ignored) {}
        invalidate();
    }

    public void saveLayout(Context ctx) {
        new PocketBrosSettings(ctx).setControlsJson(GSON.toJson(elements));
    }

    public void resetLayout(Context ctx) {
        new PocketBrosSettings(ctx).setControlsJson(null);
        loadLayout(ctx);
    }

    private String readDefaultAsset(Context ctx) {
        try (InputStream is = ctx.getAssets().open("default_controls.json")) {
            byte[] data = new byte[is.available()];
            int read = is.read(data);
            return new String(data, 0, Math.max(0, read), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "[]";
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        if (editMode && snapToGrid) {
            float step = 24f * density;
            for (float gx = step; gx < w; gx += step) canvas.drawLine(gx, 0, gx, h, gridPaint);
            for (float gy = step; gy < h; gy += step) canvas.drawLine(0, gy, w, gy, gridPaint);
        }

        for (ControlElement el : elements) {
            if (!editMode && controlsHidden && !"TOGGLE_CONTROLS".equals(el.type)) continue;
            drawElement(canvas, el, w, h);
        }

        if (ringVisible) {
            float r = 28f * density;
            tmpRect.set(ringX - r, ringY - r, ringX + r, ringY + r);
            canvas.drawArc(tmpRect, 0, 360, false, ringBgPaint);
            canvas.drawArc(tmpRect, -90, 360f * ringProgress, false, ringFgPaint);
        }
    }

    private void drawElement(Canvas canvas, ControlElement el, int w, int h) {
        float cx = el.x * w;
        float cy = el.y * h;
        float base = 44f * density * el.scale;
        int alphaByte = (int) (Math.max(0.15f, Math.min(1f, el.alpha)) * 255);
        boolean lit = el.active || el.toggleOn;

        bgPaint.setColor(lit ? 0xFFB8862E : 0xFF1A1612);
        bgPaint.setAlpha(lit ? Math.min(240, alphaByte + 70) : alphaByte);

        if (editMode && el == selected) {
            borderPaint.setColor(0xFFFFD166);
        } else {
            borderPaint.setColor(lit ? 0xFFFFD98A : 0xFFD9A441);
            borderPaint.setAlpha(Math.min(255, alphaByte + 55));
        }

        if ("CIRCLE".equals(el.shape)) {
            float r = base * 0.55f;
            canvas.drawCircle(cx, cy, r, bgPaint);
            canvas.drawCircle(cx, cy, r, borderPaint);
        } else {
            float hw = Math.max(base * 0.72f, (el.label != null ? el.label.length() : 2) * 5.2f * density * el.scale + 12f * density);
            float hh = base * 0.44f;
            tmpRect.set(cx - hw, cy - hh, cx + hw, cy + hh);
            float rad = 10f * density;
            canvas.drawRoundRect(tmpRect, rad, rad, bgPaint);
            canvas.drawRoundRect(tmpRect, rad, rad, borderPaint);
        }

        textPaint.setTextSize(12.5f * density * Math.max(0.8f, el.scale));
        textPaint.setAlpha(Math.min(255, alphaByte + 95));
        float textY = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;
        canvas.drawText(el.label == null ? "" : el.label, cx, textY, textPaint);
    }

    private ControlElement hitTest(float x, float y) {
        int w = getWidth(), h = getHeight();
        for (int i = elements.size() - 1; i >= 0; i--) {
            ControlElement el = elements.get(i);
            if (!editMode && controlsHidden && !"TOGGLE_CONTROLS".equals(el.type)) continue;
            float cx = el.x * w;
            float cy = el.y * h;
            float base = 44f * density * el.scale;
            float hw = "CIRCLE".equals(el.shape)
                    ? base * 0.62f
                    : Math.max(base * 0.78f, (el.label != null ? el.label.length() : 2) * 5.5f * density * el.scale + 14f * density);
            float hh = "CIRCLE".equals(el.shape) ? base * 0.62f : base * 0.52f;
            if (Math.abs(x - cx) <= hw && Math.abs(y - cy) <= hh) {
                return el;
            }
        }
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (editMode) return handleEditTouch(event);

        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        int pid = event.getPointerId(idx);

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            ControlElement hit = hitTest(event.getX(idx), event.getY(idx));
            if (hit == null) return false;
            hit.pointerId = pid;
            hit.active = true;
            triggerDown(hit);
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            boolean handled = false;
            for (ControlElement el : elements) {
                if (el.pointerId == pid) {
                    el.pointerId = -1;
                    el.active = false;
                    triggerUp(el);
                    handled = true;
                }
            }
            if (handled) invalidate();
            return handled;
        }

        for (ControlElement el : elements) {
            if (el.active) return true;
        }
        return false;
    }

    private boolean handleEditTouch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX(), y = event.getY();
        int w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                selected = hitTest(x, y);
                dragging = selected;
                if (callback != null) callback.onElementSelected(selected);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging != null) {
                    dragging.x = Math.max(0.03f, Math.min(0.97f, x / w));
                    dragging.y = Math.max(0.04f, Math.min(0.96f, y / h));
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging != null && snapToGrid) {
                    float step = 24f * density;
                    float sx = Math.round((dragging.x * w) / step) * step;
                    float sy = Math.round((dragging.y * h) / step) * step;
                    dragging.x = Math.max(0.03f, Math.min(0.97f, sx / w));
                    dragging.y = Math.max(0.04f, Math.min(0.96f, sy / h));
                }
                dragging = null;
                invalidate();
                return true;
        }
        return true;
    }

    private void triggerDown(ControlElement el) {
        vibrate(9);
        switch (el.type) {
            case "TOGGLE_CONTROLS":
                controlsHidden = !controlsHidden;
                el.toggleOn = controlsHidden;
                return;
            case "TOGGLE_HOVER":
                el.toggleOn = !el.toggleOn;
                if (callback != null) callback.onToggleHoverMode(el.toggleOn);
                return;
            case "KEYBOARD":
                if (callback != null) callback.onShowKeyboard();
                return;
            case "MOUSE_RIGHT":
                if (xServer != null) xServer.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT);
                return;
            case "SCROLL_UP":
                if (xServer != null) {
                    xServer.injectPointerButtonPress(Pointer.Button.BUTTON_SCROLL_UP);
                    handler.postDelayed(() -> {
                        if (xServer != null) xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_SCROLL_UP);
                    }, 25);
                }
                return;
            case "SCROLL_DOWN":
                if (xServer != null) {
                    xServer.injectPointerButtonPress(Pointer.Button.BUTTON_SCROLL_DOWN);
                    handler.postDelayed(() -> {
                        if (xServer != null) xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_SCROLL_DOWN);
                    }, 25);
                }
                return;
            case "KEY":
                XKeycode kc = resolveKey(el.binding);
                if (kc != null && xServer != null) {
                    if (el.isToggle) {
                        el.toggleOn = !el.toggleOn;
                        if (el.toggleOn) xServer.injectKeyPress(kc);
                        else xServer.injectKeyRelease(kc);
                    } else {
                        xServer.injectKeyPress(kc);
                    }
                }
                break;
        }
    }

    private void triggerUp(ControlElement el) {
        if ("MOUSE_RIGHT".equals(el.type)) {
            if (xServer != null) xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
            return;
        }
        if ("KEY".equals(el.type) && !el.isToggle) {
            XKeycode kc = resolveKey(el.binding);
            if (kc != null && xServer != null) xServer.injectKeyRelease(kc);
        }
    }

    private static XKeycode resolveKey(String name) {
        if (name == null) return null;
        try {
            return XKeycode.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void vibrate(long ms) {
        haptics.vibrate(ms);
    }

    public void release() {
        handler.removeCallbacksAndMessages(null);
        for (ControlElement el : elements) {
            if (el.active || el.toggleOn) {
                if ("MOUSE_RIGHT".equals(el.type) && xServer != null) {
                    xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
                } else if ("KEY".equals(el.type) && xServer != null) {
                    XKeycode kc = resolveKey(el.binding);
                    if (kc != null) xServer.injectKeyRelease(kc);
                }
                el.active = false;
                el.toggleOn = false;
                el.pointerId = -1;
            }
        }
    }
}
