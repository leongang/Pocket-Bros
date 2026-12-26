package com.pocketbros.ui;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.pocketbros.PocketBrosApp;
import com.pocketbros.R;
import com.pocketbros.runtime.ModManager;
import com.pocketbros.runtime.PocketBrosSettings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ModsActivity extends AppCompatActivity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<ModManager.ModEntry> mods = new ArrayList<>();
    private ModAdapter adapter;
    private TextView tvEmpty;
    private PocketBrosSettings settings;

    private final ActivityResultLauncher<String[]> modPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onModPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mods);
        settings = new PocketBrosSettings(this);

        tvEmpty = findViewById(R.id.tvEmptyMods);
        RecyclerView rv = findViewById(R.id.rvMods);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ModAdapter();
        rv.setAdapter(adapter);

        MaterialSwitch swMobile = findViewById(R.id.swMobileUiMod);
        swMobile.setChecked(settings.isMobileUiModEnabled());
        swMobile.setOnCheckedChangeListener((b, checked) -> applyMobileUiMod(checked));

        findViewById(R.id.btnImportMod).setOnClickListener(v ->
                modPicker.launch(new String[]{"application/zip", "application/octet-stream", "*/*"}));

        reloadMods();
    }

    private void applyMobileUiMod(boolean enable) {
        settings.setMobileUiModEnabled(enable);
        File target = new File(PocketBrosApp.get().getGameDir(), "data/" + ModManager.MOBILE_UI_MOD_NAME);
        if (enable) {
            target.getParentFile().mkdirs();
            try (InputStream in = getAssets().open("mods/" + ModManager.MOBILE_UI_MOD_NAME);
                 OutputStream out = new FileOutputStream(target)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                Toast.makeText(this, "Mobile UI mod enabled", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else {
            if (target.exists()) target.delete();
            Toast.makeText(this, "Mobile UI mod disabled", Toast.LENGTH_SHORT).show();
        }
    }

    private void onModPicked(Uri uri) {
        if (uri == null) return;
        executor.execute(() -> {
            String rawName = "mod_" + System.currentTimeMillis() + ".zip";
            try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0 && c.getString(idx) != null) rawName = c.getString(idx);
                }
            }
            String safeName = new File(rawName).getName();
            File dst = new File(PocketBrosApp.get().getGameDir(), "data/" + safeName);
            dst.getParentFile().mkdirs();
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(dst)) {
                if (in == null) throw new RuntimeException("Cannot open file");
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Imported " + safeName, Toast.LENGTH_SHORT).show();
                    reloadMods();
                });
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

    private void reloadMods() {
        mods.clear();
        mods.addAll(ModManager.listUserMods(PocketBrosApp.get().getGameDir()));
        tvEmpty.setVisibility(mods.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private final class ModAdapter extends RecyclerView.Adapter<ModVH> {
        @NonNull
        @Override
        public ModVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_mod, parent, false);
            return new ModVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ModVH h, int pos) {
            ModManager.ModEntry e = mods.get(pos);
            h.tvName.setText(e.displayName);
            h.tvSize.setText(String.format(Locale.US, "%.2f MB", e.sizeBytes / (1024.0 * 1024.0)));
            h.sw.setOnCheckedChangeListener(null);
            h.sw.setChecked(e.enabled);
            h.sw.setOnCheckedChangeListener((b, checked) -> {
                if (ModManager.setModEnabled(e, checked)) {
                    reloadMods();
                } else {
                    Toast.makeText(ModsActivity.this, "Could not toggle mod", Toast.LENGTH_SHORT).show();
                }
            });
        }

        @Override
        public int getItemCount() { return mods.size(); }
    }

    private static final class ModVH extends RecyclerView.ViewHolder {
        final TextView tvName, tvSize;
        final MaterialSwitch sw;
        ModVH(View v) {
            super(v);
            tvName = v.findViewById(R.id.tvModName);
            tvSize = v.findViewById(R.id.tvModSize);
            sw = v.findViewById(R.id.swModEnabled);
        }
    }
}
