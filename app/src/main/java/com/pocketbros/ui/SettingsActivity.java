package com.pocketbros.ui;

import android.net.Uri;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.pocketbros.PocketBrosApp;
import com.pocketbros.R;
import com.pocketbros.runtime.PocketBrosSettings;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class SettingsActivity extends AppCompatActivity {

    private final String[] resolutions = {
            PocketBrosSettings.RES_1600_720,
            PocketBrosSettings.RES_1280_720,
            PocketBrosSettings.RES_1920_864,
            PocketBrosSettings.RES_1440_720
    };
    private final String[] drivers = {
            PocketBrosSettings.DRIVER_TURNIP_840,
            PocketBrosSettings.DRIVER_TURNIP_V27,
            PocketBrosSettings.DRIVER_SYSTEM
    };
    private final String[] fexPresets = {
            PocketBrosSettings.FEX_BALANCED,
            PocketBrosSettings.FEX_PERFORMANCE,
            PocketBrosSettings.FEX_COMPATIBILITY
    };
    private final String[] overlayLabels = {"Off", "FPS Only", "Full (FPS + RAM + Temp)"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private PocketBrosSettings settings;
    private Spinner spRes, spDriver, spFex, spOverlay;
    private MaterialSwitch swGl30, swNoHw, swNoSound, swDragPan, swStylus, swHaptic;
    private EditText etExtraEnv;

    private final ActivityResultLauncher<String> exportSavesPicker =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), this::exportSavesToUri);
    private final ActivityResultLauncher<String[]> importSavesPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::importSavesFromUri);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        settings = new PocketBrosSettings(this);

        spRes = findViewById(R.id.spResolution);
        spDriver = findViewById(R.id.spDriver);
        spFex = findViewById(R.id.spFexPreset);
        spOverlay = findViewById(R.id.spOverlayMode);
        swGl30 = findViewById(R.id.swGl30);
        swNoHw = findViewById(R.id.swNoHwCursor);
        swNoSound = findViewById(R.id.swNoSound);
        swDragPan = findViewById(R.id.swDragPan);
        swStylus = findViewById(R.id.swStylusHover);
        swHaptic = findViewById(R.id.swHaptic);
        etExtraEnv = findViewById(R.id.etExtraEnv);

        spRes.setAdapter(adapter(resolutions));
        spDriver.setAdapter(adapter(new String[]{"Turnip 840 (Bundled, S26 Ultra)", "Turnip v27.0.0-GN2", "System Qualcomm Vulkan"}));
        spFex.setAdapter(adapter(new String[]{"Balanced (Recommended)", "Performance (Fastest)", "Compatibility (Strict)"}));
        spOverlay.setAdapter(adapter(overlayLabels));

        spRes.setSelection(indexOf(resolutions, settings.getResolution()));
        spDriver.setSelection(indexOf(drivers, settings.getDriver()));
        spFex.setSelection(indexOf(fexPresets, settings.getFexPreset()));
        spOverlay.setSelection(Math.max(0, Math.min(2, settings.getFpsOverlayMode())));

        swGl30.setChecked(settings.isGl30Enabled());
        swNoHw.setChecked(settings.isNoHwCursor());
        swNoSound.setChecked(settings.isNoSound());
        swDragPan.setChecked(settings.isDragPanEnabled());
        swStylus.setChecked(settings.isStylusHoverEnabled());
        swHaptic.setChecked(settings.isHapticEnabled());
        etExtraEnv.setText(settings.getExtraEnvVars());

        findViewById(R.id.btnExportSaves).setOnClickListener(v ->
                exportSavesPicker.launch("battle_brothers_saves.zip"));
        findViewById(R.id.btnImportSaves).setOnClickListener(v ->
                importSavesPicker.launch(new String[]{"application/zip", "*/*"}));
        findViewById(R.id.btnSaveSettings).setOnClickListener(v -> {
            settings.setResolution(resolutions[spRes.getSelectedItemPosition()]);
            settings.setDriver(drivers[spDriver.getSelectedItemPosition()]);
            settings.setFexPreset(fexPresets[spFex.getSelectedItemPosition()]);
            settings.setFpsOverlayMode(spOverlay.getSelectedItemPosition());
            settings.setGl30Enabled(swGl30.isChecked());
            settings.setNoHwCursor(swNoHw.isChecked());
            settings.setNoSound(swNoSound.isChecked());
            settings.setDragPanEnabled(swDragPan.isChecked());
            settings.setStylusHoverEnabled(swStylus.isChecked());
            settings.setHapticEnabled(swHaptic.isChecked());
            settings.setExtraEnvVars(etExtraEnv.getText().toString());
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private void exportSavesToUri(Uri uri) {
        if (uri == null) return;
        executor.execute(() -> {
            File dir = new File(PocketBrosApp.get().getSavesDir(), "savegames");
            File[] files = dir.listFiles();
            try (OutputStream os = getContentResolver().openOutputStream(uri);
                 ZipOutputStream zos = new ZipOutputStream(os)) {
                int n = 0;
                if (files != null) {
                    byte[] buf = new byte[32768];
                    for (File f : files) {
                        if (!f.isFile()) continue;
                        zos.putNextEntry(new ZipEntry("savegames/" + f.getName()));
                        try (InputStream in = new FileInputStream(f)) {
                            int r;
                            while ((r = in.read(buf)) != -1) zos.write(buf, 0, r);
                        }
                        zos.closeEntry();
                        n++;
                    }
                }
                int count = n;
                runOnUiThread(() -> Toast.makeText(this, "Exported " + count + " save files", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void importSavesFromUri(Uri uri) {
        if (uri == null) return;
        executor.execute(() -> {
            File dir = new File(PocketBrosApp.get().getSavesDir(), "savegames");
            dir.mkdirs();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry e;
                byte[] buf = new byte[32768];
                int n = 0;
                while ((e = zis.getNextEntry()) != null) {
                    if (!e.isDirectory() && e.getName().toLowerCase().endsWith(".sav")) {
                        String base = new File(e.getName()).getName();
                        try (OutputStream out = new FileOutputStream(new File(dir, base))) {
                            int r;
                            while ((r = zis.read(buf)) != -1) out.write(buf, 0, r);
                        }
                        n++;
                    }
                    zis.closeEntry();
                }
                int count = n;
                runOnUiThread(() -> Toast.makeText(this, "Imported " + count + " saves", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private ArrayAdapter<String> adapter(String[] items) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
        return a;
    }

    private int indexOf(String[] arr, String val) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(val)) return i;
        return 0;
    }
}
