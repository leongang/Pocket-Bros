package com.pocketbros.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.pocketbros.PocketBrosApp;
import com.pocketbros.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class LogsActivity extends AppCompatActivity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView tvLog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_logs);
        tvLog = findViewById(R.id.tvLogContent);

        findViewById(R.id.btnTabWine).setOnClickListener(v -> showFile(PocketBrosApp.get().getWineLogFile()));
        findViewById(R.id.btnTabGame).setOnClickListener(v -> showFile(PocketBrosApp.get().getGameLogHtmlFile()));
        findViewById(R.id.btnTabApp).setOnClickListener(v -> showFile(PocketBrosApp.get().getAppLogFile()));
        findViewById(R.id.btnShareLogs).setOnClickListener(v -> shareLogsZip());

        showFile(PocketBrosApp.get().getWineLogFile());
    }

    private void showFile(File f) {
        if (!f.isFile()) {
            tvLog.setText("(File not generated yet: " + f.getName() + ")");
            return;
        }
        try {
            long len = f.length();
            long skip = Math.max(0, len - 65536);
            try (InputStream in = new FileInputStream(f)) {
                long remaining = skip;
                while (remaining > 0) {
                    long skipped = in.skip(remaining);
                    if (skipped <= 0) break;
                    remaining -= skipped;
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream((int) Math.min(len, 65536));
                byte[] buf = new byte[8192];
                int read;
                while (baos.size() < 65536 && (read = in.read(buf, 0, Math.min(buf.length, 65536 - baos.size()))) != -1) {
                    baos.write(buf, 0, read);
                }
                String text = new String(baos.toByteArray(), StandardCharsets.UTF_8);
                tvLog.setText((skip > 0 ? "... (showing last 64 KB)\n" : "") + text);
            }
        } catch (Exception e) {
            tvLog.setText("Error reading " + f.getName() + ": " + e.getMessage());
        }
    }

    private void shareLogsZip() {
        executor.execute(() -> {
            try {
                File zip = new File(getCacheDir(), "pocketbros_logs.zip");
                File[] targets = {
                        PocketBrosApp.get().getWineLogFile(),
                        PocketBrosApp.get().getGameLogHtmlFile(),
                        PocketBrosApp.get().getAppLogFile()
                };
                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
                    byte[] buf = new byte[16384];
                    for (File f : targets) {
                        if (!f.isFile()) continue;
                        zos.putNextEntry(new ZipEntry(f.getName()));
                        try (InputStream in = new FileInputStream(f)) {
                            int n;
                            while ((n = in.read(buf)) != -1) zos.write(buf, 0, n);
                        }
                        zos.closeEntry();
                    }
                }
                Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", zip);
                runOnUiThread(() -> {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("application/zip");
                    i.putExtra(Intent.EXTRA_STREAM, uri);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(i, "Share Pocket Bros Logs"));
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Share failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
