package com.pocketbros.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.pocketbros.PocketBrosApp;
import com.pocketbros.input.BattleBrothersTouchHandler;
import com.pocketbros.input.ControlElement;
import com.pocketbros.input.InputControlsView;
import com.pocketbros.runtime.BattleBrothersLauncher;
import com.pocketbros.runtime.PocketBrosSettings;
import com.pocketbros.widget.XServerView;
import com.pocketbros.xserver.XKeycode;
import com.pocketbros.xserver.XServer;

import java.util.concurrent.atomic.AtomicLong;

public class GameActivity extends AppCompatActivity {

    private BattleBrothersLauncher launcher;
    private XServerView xServerView;
    private BattleBrothersTouchHandler touchHandler;
    private InputControlsView controlsView;
    private PerfOverlayView perfOverlay;
    private TextView tvBootBanner;
    private final AtomicLong frameCount = new AtomicLong(0);
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean firstFrameSeen;

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        PocketBrosSettings settings = new PocketBrosSettings(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        launcher = new BattleBrothersLauncher(this, settings);
        XServer xServer = launcher.startEnvironment();

        // X11 OpenGL ES view
        xServerView = new XServerView(this, xServer);
        xServerView.setFocusable(true);
        xServerView.setFocusableInTouchMode(true);
        xServer.setRenderer(xServerView.getRenderer());
        root.addView(xServerView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Count rendered frames for PerfOverlayView
        xServer.windowManager.addOnWindowModificationListener(new com.pocketbros.xserver.WindowManager.OnWindowModificationListener() {
            @Override
            public void onUpdateWindowContent(com.pocketbros.xserver.Window window) {
                frameCount.incrementAndGet();
                if (!firstFrameSeen && window.getWidth() > 200) {
                    firstFrameSeen = true;
                    uiHandler.post(() -> {
                        if (tvBootBanner != null) tvBootBanner.setVisibility(View.GONE);
                    });
                }
            }
        });

        // Battle Brothers touch & S-Pen handler
        touchHandler = new BattleBrothersTouchHandler(this, xServer);
        touchHandler.setLongPressMs(settings.getLongPressMs());
        touchHandler.setDragPanEnabled(settings.isDragPanEnabled());
        touchHandler.setHapticEnabled(settings.isHapticEnabled());
        touchHandler.setStylusHoverEnabled(settings.isStylusHoverEnabled());

        // On-screen controls overlay
        controlsView = new InputControlsView(this);
        controlsView.setXServer(xServer);
        controlsView.setHapticEnabled(settings.isHapticEnabled());
        controlsView.setActionCallback(new InputControlsView.ActionCallback() {
            @Override
            public void onToggleHoverMode(boolean enabled) {
                touchHandler.setHoverInspectMode(enabled);
                Toast.makeText(GameActivity.this,
                        enabled ? "Inspect Mode: drag moves cursor" : "Pan Mode: drag pans camera",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onShowKeyboard() {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                xServerView.requestFocus();
                if (imm != null) imm.toggleSoftInput(InputMethodManager.SHOW_FORCED, 0);
            }

            @Override
            public void onElementSelected(ControlElement el) {}
        });
        touchHandler.setRingListener((v, x, y, p) -> controlsView.updateLongPressRing(v, x, y, p));
        root.addView(controlsView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Forward unhandled touches & ALL S-Pen hover events to BattleBrothersTouchHandler
        xServerView.setOnTouchListener((v, event) -> {
            touchHandler.setViewportSize(v.getWidth(), v.getHeight());
            return touchHandler.onTouchEvent(event);
        });
        xServerView.setOnHoverListener((v, event) -> {
            touchHandler.setViewportSize(v.getWidth(), v.getHeight());
            return touchHandler.onHoverEvent(event);
        });
        controlsView.setOnHoverListener((v, event) -> {
            touchHandler.setViewportSize(v.getWidth(), v.getHeight());
            return touchHandler.onHoverEvent(event);
        });

        // Boot status banner (auto-hides once game renders)
        tvBootBanner = new TextView(this);
        tvBootBanner.setText("Starting Battle Brothers (Bionic Wine + FEXCore + Zink)...");
        tvBootBanner.setTextColor(0xFFF3E6C8);
        tvBootBanner.setBackgroundColor(0xCC1E1914);
        tvBootBanner.setPadding(28, 16, 28, 16);
        FrameLayout.LayoutParams bannerLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        bannerLp.gravity = Gravity.CENTER;
        root.addView(tvBootBanner, bannerLp);

        // Perf HUD overlay
        perfOverlay = new PerfOverlayView(this);
        perfOverlay.setFrameCounter(frameCount::get);
        perfOverlay.setMode(settings.getFpsOverlayMode());
        FrameLayout.LayoutParams hudLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        hudLp.gravity = Gravity.TOP | Gravity.END;
        hudLp.topMargin = 14;
        hudLp.rightMargin = 14;
        root.addView(perfOverlay, hudLp);

        setContentView(root);
        hideSystemBars();
        perfOverlay.start();

        // Spawn Wine + BattleBrothers.exe on background thread
        new Thread(() -> {
            try {
                launcher.launchGame(new BattleBrothersLauncher.SessionListener() {
                    @Override
                    public void onLogLine(String line) {
                        if (!firstFrameSeen && (line.contains("err:") || line.contains("Mesa"))) {
                            uiHandler.post(() -> {
                                if (tvBootBanner != null && !firstFrameSeen) {
                                    tvBootBanner.setText(line.length() > 90 ? line.substring(0, 90) : line);
                                }
                            });
                        }
                    }

                    @Override
                    public void onProcessExited(int exitCode) {
                        PocketBrosApp.log("Battle Brothers exited: code=" + exitCode);
                        uiHandler.post(() -> {
                            Toast.makeText(GameActivity.this,
                                    "Battle Brothers exited (code " + exitCode + "). Check Logs.",
                                    Toast.LENGTH_LONG).show();
                            finish();
                        });
                    }
                });
            } catch (Exception e) {
                PocketBrosApp.log("Launch failed: " + e.getMessage());
                uiHandler.post(() -> {
                    Toast.makeText(this, "Launch failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        }, "PocketBros-Launch").start();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
            if (launcher != null && launcher.getXServer() != null) {
                XServer xs = launcher.getXServer();
                xs.injectKeyPress(XKeycode.KEY_ESC);
                uiHandler.postDelayed(() -> xs.injectKeyRelease(XKeycode.KEY_ESC), 35);
                return true;
            }
        }
        if (launcher != null && launcher.getXServer() != null) {
            if (launcher.getXServer().keyboard.onKeyEvent(event)) {
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (xServerView != null) xServerView.onResume();
        if (perfOverlay != null) perfOverlay.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (perfOverlay != null) perfOverlay.stop();
        if (xServerView != null) xServerView.onPause();
    }

    @Override
    protected void onDestroy() {
        if (controlsView != null) controlsView.release();
        if (touchHandler != null) touchHandler.release();
        if (launcher != null) launcher.stop();
        super.onDestroy();
    }

    private void hideSystemBars() {
        if (getWindow() == null || getWindow().peekDecorView() == null) return;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
}
