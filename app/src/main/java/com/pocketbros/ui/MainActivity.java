package com.pocketbros.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.pocketbros.PocketBrosApp;
import com.pocketbros.R;
import com.pocketbros.core.GPUInformation;
import com.pocketbros.runtime.ModManager;
import com.pocketbros.runtime.RuntimeInstaller;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView tvGameSummary, tvRuntimeStatus, tvRuntimeDetail, tvGpuFooter;
    private ProgressBar pbRuntime;
    private MaterialButton btnPlay, btnRuntime, btnImportZip, btnImportFolder;
    private volatile boolean installing;

    private final ActivityResultLauncher<String[]> zipPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onGameZipPicked);
    private final ActivityResultLauncher<Uri> folderPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), this::onGameFolderPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvGameSummary = findViewById(R.id.tvGameSummary);
        tvRuntimeStatus = findViewById(R.id.tvRuntimeStatus);
        tvRuntimeDetail = findViewById(R.id.tvRuntimeDetail);
        tvGpuFooter = findViewById(R.id.tvGpuFooter);
        pbRuntime = findViewById(R.id.pbRuntime);
        btnPlay = findViewById(R.id.btnPlay);
        btnRuntime = findViewById(R.id.btnRuntime);
        btnImportZip = findViewById(R.id.btnImportZip);
        btnImportFolder = findViewById(R.id.btnImportFolder);

        btnPlay.setOnClickListener(v -> launchGame());
        btnRuntime.setOnClickListener(v -> startRuntimeInstall(false));
        btnImportZip.setOnClickListener(v -> zipPicker.launch(new String[]{"application/zip", "application/octet-stream", "*/*"}));
        btnImportFolder.setOnClickListener(v -> folderPicker.launch(null));

        findViewById(R.id.btnMods).setOnClickListener(v -> startActivity(new Intent(this, ModsActivity.class)));
        findViewById(R.id.btnControls).setOnClickListener(v -> startActivity(new Intent(this, ControlsEditorActivity.class)));
        findViewById(R.id.btnSettings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.btnLogs).setOnClickListener(v -> startActivity(new Intent(this, LogsActivity.class)));

        probeGpuFooter();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        File gameDir = PocketBrosApp.get().getGameDir();
        File savesDir = PocketBrosApp.get().getSavesDir();
        boolean gameReady = ModManager.isGameInstalled(gameDir);
        int dats = ModManager.countStockDats(gameDir);
        int mods = ModManager.listUserMods(gameDir).size();
        int saves = ModManager.countSaves(savesDir);

        if (gameReady) {
            tvGameSummary.setText("Installed • " + dats + " data packs • " + mods + " mods • " + saves + " saves");
        } else {
            tvGameSummary.setText("Not installed — import Battle Brothers ZIP/folder or run tools/deploy.ps1 -PushGame");
        }

        boolean rtReady = RuntimeInstaller.isInstalled(this);
        if (rtReady) {
            String ver = RuntimeInstaller.getInstalledVersion(this);
            tvRuntimeStatus.setText("Ready (" + (ver != null ? ver : "installed") + ") — Bionic Wine ARM64EC + FEXCore");
            btnRuntime.setText(R.string.btn_repair_runtime);
        } else {
            tvRuntimeStatus.setText("Not installed — required before launching Battle Brothers");
            btnRuntime.setText(R.string.btn_install_runtime);
        }

        btnPlay.setEnabled(gameReady && rtReady && !installing);
        btnPlay.setAlpha((gameReady && rtReady && !installing) ? 1f : 0.55f);
    }

    private void probeGpuFooter() {
        executor.execute(() -> {
            try {
                String renderer = GPUInformation.getRenderer();
                String vkVer = GPUInformation.getVersion();
                if (renderer != null && !renderer.isEmpty()) {
                    runOnUiThread(() -> tvGpuFooter.setText(renderer + " • Vulkan " + vkVer + " • Mesa Zink • FEXCore"));
                }
            } catch (Throwable ignored) {}
        });
    }

    private void startRuntimeInstall(boolean force) {
        if (installing) return;
        installing = true;
        btnRuntime.setEnabled(false);
        btnPlay.setEnabled(false);
        pbRuntime.setVisibility(View.VISIBLE);
        tvRuntimeDetail.setVisibility(View.VISIBLE);
        pbRuntime.setProgress(0);

        executor.execute(() -> {
            RuntimeInstaller installer = new RuntimeInstaller(this);
            try {
                installer.installOrRepair(force, (pct, status, detail) -> runOnUiThread(() -> {
                    pbRuntime.setProgress(pct);
                    tvRuntimeStatus.setText(status);
                    tvRuntimeDetail.setText(detail);
                }));
                runOnUiThread(() -> {
                    installing = false;
                    btnRuntime.setEnabled(true);
                    pbRuntime.setVisibility(View.GONE);
                    tvRuntimeDetail.setVisibility(View.GONE);
                    Toast.makeText(this, "Runtime ready!", Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            } catch (Exception e) {
                PocketBrosApp.log("Runtime install failed: " + e.getMessage());
                runOnUiThread(() -> {
                    installing = false;
                    btnRuntime.setEnabled(true);
                    pbRuntime.setVisibility(View.GONE);
                    tvRuntimeStatus.setText("Install failed: " + e.getMessage());
                    tvRuntimeDetail.setText("Check internet connection or push via tools/deploy.ps1 -PushRuntime");
                    Toast.makeText(this, "Runtime install failed", Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            }
        });
    }

    private interface ImportTask {
        void run() throws Exception;
    }

    private void runGameImport(String initialMsg, ImportTask task) {
        tvGameSummary.setText(initialMsg);
        btnImportZip.setEnabled(false);
        btnImportFolder.setEnabled(false);
        executor.execute(() -> {
            try {
                task.run();
                RuntimeInstaller.ensureDriveLinks(this);
                runOnUiThread(() -> {
                    btnImportZip.setEnabled(true);
                    btnImportFolder.setEnabled(true);
                    Toast.makeText(this, "Game imported!", Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    btnImportZip.setEnabled(true);
                    btnImportFolder.setEnabled(true);
                    Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            }
        });
    }

    private void onGameZipPicked(Uri uri) {
        if (uri == null) return;
        runGameImport("Importing Battle Brothers ZIP...", () ->
                GameImporter.importFromZip(this, uri, PocketBrosApp.get().getGameDir(),
                        msg -> runOnUiThread(() -> tvGameSummary.setText(msg))));
    }

    private void onGameFolderPicked(Uri uri) {
        if (uri == null) return;
        runGameImport("Importing Battle Brothers folder...", () ->
                GameImporter.importFromTree(this, uri, PocketBrosApp.get().getGameDir(),
                        msg -> runOnUiThread(() -> tvGameSummary.setText(msg))));
    }

    private void launchGame() {
        if (!ModManager.isGameInstalled(PocketBrosApp.get().getGameDir())) {
            Toast.makeText(this, "Import Battle Brothers first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!RuntimeInstaller.isInstalled(this)) {
            Toast.makeText(this, "Install runtime first", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(new Intent(this, GameActivity.class));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
