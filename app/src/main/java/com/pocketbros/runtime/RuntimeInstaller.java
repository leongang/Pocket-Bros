package com.pocketbros.runtime;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;

import com.pocketbros.PocketBrosApp;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Downloads (or consumes pre-staged {@code runtime_cache/}) and installs the Bionic Wine ARM64EC
 * + FEXCore + Mesa Zink + Adreno 840 Turnip + ALSA runtime into {@code files/imagefs/}.
 */
public final class RuntimeInstaller {

    public interface ProgressCallback {
        void onStep(int percent, String status, String detail);
    }

    private static final String READY_MARKER = ".pocketbros_runtime_ready";
    private static final String PROTON_DIR_NAME = "proton-11.0-3-arm64ec";

    private final Context context;
    private final OkHttpClient client;
    private volatile boolean cancelled;

    public RuntimeInstaller(Context context) {
        this.context = context.getApplicationContext();
        this.client = new OkHttpClient.Builder()
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build();
    }

    public void cancel() {
        cancelled = true;
    }

    public static File getImageFsDir(Context ctx) {
        return new File(ctx.getFilesDir(), "imagefs");
    }

    public static File getWineDir(Context ctx) {
        return new File(getImageFsDir(ctx), "opt/" + PROTON_DIR_NAME);
    }

    public static File getWrapperIcdFile(Context ctx) {
        return new File(getImageFsDir(ctx), "usr/share/vulkan/icd.d/wrapper_icd.aarch64.json");
    }

    public static File getTurnipV27Dir(Context ctx) {
        return new File(getImageFsDir(ctx), "usr/lib/turnip_v27");
    }

    public static String getTurnipV27LibName(Context ctx) {
        File meta = new File(getTurnipV27Dir(ctx), ".lib_name");
        if (meta.isFile()) {
            try {
                String n = new String(java.nio.file.Files.readAllBytes(meta.toPath())).trim();
                if (!n.isEmpty()) return n;
            } catch (IOException ignored) {}
        }
        File so = findFileRecursive(getTurnipV27Dir(ctx), ".so");
        return so != null ? so.getName() : null;
    }

    public static boolean isInstalled(Context ctx) {
        File marker = new File(getImageFsDir(ctx), READY_MARKER);
        File wineBin = new File(getWineDir(ctx), "bin/wine");
        return marker.isFile() && wineBin.exists();
    }

    public static String getInstalledVersion(Context ctx) {
        File marker = new File(getImageFsDir(ctx), READY_MARKER);
        if (!marker.isFile()) return null;
        try {
            return new String(java.nio.file.Files.readAllBytes(marker.toPath())).trim();
        } catch (IOException e) {
            return null;
        }
    }

    public void installOrRepair(boolean forceRedownload, ProgressCallback cb) throws IOException {
        cancelled = false;
        File imageFs = getImageFsDir(context);
        File cacheDir = new File(context.getFilesDir(), "runtime_cache");
        File gameDir = new File(context.getFilesDir(), "game");
        File savesDir = new File(context.getFilesDir(), "saves");
        imageFs.mkdirs();
        cacheDir.mkdirs();
        gameDir.mkdirs();
        new File(savesDir, "savegames").mkdirs();

        // Clean up any stale nested directories or previous Proton prefix so prefixPack.txz installs cleanly
        deleteRecursive(new File(imageFs, "usr/usr"));
        deleteRecursive(new File(imageFs, "home/xuser/.wine"));

        // Step 1: Base Bionic imagefs.txz
        File imageFsArchive = new File(cacheDir, RuntimeManifest.IMAGEFS_CACHE_NAME);
        if (forceRedownload && imageFsArchive.exists()) imageFsArchive.delete();
        if (!imageFsArchive.isFile() || imageFsArchive.length() < 1_000_000L) {
            report(cb, 2, "Downloading base Bionic runtime...", "Range-fetching assets/imagefs.txz");
            RemoteZipEntryDownloader.downloadEntry(
                    client,
                    RuntimeManifest.IMAGEFS_SOURCE_APK_PRIMARY,
                    RuntimeManifest.IMAGEFS_ENTRY_NAME,
                    imageFsArchive,
                    (read, total) -> {
                        int sub = total > 0 ? (int) (read * 22L / total) : 0;
                        report(cb, 2 + sub, "Downloading base Bionic runtime...",
                                formatMb(read) + " / " + formatMb(total));
                    }
            );
        }
        checkCancel();
        report(cb, 25, "Extracting base Bionic imagefs...", "Please wait");
        TarExtractor.extractTarAuto(imageFsArchive, imageFs, null);
        ensureImageFsDirs(imageFs);

        // Step 2: Download & extract runtime artifacts
        int totalArts = RuntimeManifest.REQUIRED_ARTIFACTS.size();
        for (int i = 0; i < totalArts; i++) {
            checkCancel();
            RuntimeManifest.Artifact art = RuntimeManifest.REQUIRED_ARTIFACTS.get(i);
            int basePct = 30 + (i * 55) / totalArts;
            File local = new File(cacheDir, art.fileName);
            if (forceRedownload && local.exists()) local.delete();

            if (!local.isFile() || local.length() == 0) {
                report(cb, basePct, "Downloading " + art.displayName + "...", formatMb(art.approxBytes));
                try {
                    downloadFile(art.url, local, (read, total) -> {
                        long denom = total > 0 ? total : art.approxBytes;
                        int slice = denom > 0 ? (int) (read * (55L / totalArts) / denom) : 0;
                        report(cb, basePct + slice, "Downloading " + art.displayName + "...",
                                formatMb(read) + " / " + formatMb(denom));
                    });
                } catch (IOException e) {
                    if (art.optional) {
                        PocketBrosApp.log("Optional artifact skipped (" + art.id + "): " + e.getMessage());
                        continue;
                    }
                    throw e;
                }
            }

            checkCancel();
            report(cb, basePct + (55 / totalArts), "Installing " + art.displayName + "...", art.fileName);
            extractArtifact(art, local, imageFs);
        }

        // Step 3: Install bundled Adreno 840 Turnip driver & fix wrapper ICD path
        checkCancel();
        report(cb, 88, "Installing Adreno 840 Turnip driver...", RuntimeManifest.BUNDLED_TURNIP_840_NAME);
        installBundledTurnip840(imageFs);
        File wrapperSo = new File(imageFs, "usr/lib/libvulkan_wrapper.so");
        if (wrapperSo.exists()) {
            writeIcdJson(getWrapperIcdFile(context), wrapperSo.getAbsolutePath());
        }

        // Step 4: Wire Wine prefix + FEXCore WoW64 DLLs + drive symlinks
        checkCancel();
        report(cb, 94, "Configuring Wine prefix & FEXCore WoW64...", "Linking game & saves");
        wirePrefixAndSymlinks(imageFs, gameDir, savesDir);

        // Step 5: Mark executable bits & write ready marker
        chmodWineBinaries(getWineDir(context));
        File marker = new File(imageFs, READY_MARKER);
        try (FileWriter fw = new FileWriter(marker)) {
            fw.write(RuntimeManifest.RUNTIME_VERSION);
        }
        report(cb, 100, "Runtime ready!", "Bionic Wine ARM64EC + FEXCore + Turnip 840");
        PocketBrosApp.log("Runtime installed successfully: " + RuntimeManifest.RUNTIME_VERSION);
    }

    public static void ensureDriveLinks(Context ctx) {
        File imageFs = getImageFsDir(ctx);
        File gameDir = new File(ctx.getFilesDir(), "game");
        File savesDir = new File(ctx.getFilesDir(), "saves");
        wireDriveSymlinks(imageFs, gameDir, savesDir);
    }

    private void extractArtifact(RuntimeManifest.Artifact art, File archive, File imageFs) throws IOException {
        File usrDir = new File(imageFs, "usr");
        File wineDir = new File(imageFs, "opt/" + PROTON_DIR_NAME);
        File xuserHome = new File(imageFs, "home/xuser");
        File prefixDir = new File(xuserHome, ".wine");
        xuserHome.mkdirs();
        prefixDir.mkdirs();

        switch (art.id) {
            case "opengl_zink":
            case "wrapper":
            case "extra_libs":
            case "alsa":
            case "prefix_common":
                // These archives already contain top-level usr/ or home/xuser/.wine/
                TarExtractor.extractTarAuto(archive, imageFs, null);
                break;
            case "proton":
                wineDir.mkdirs();
                TarExtractor.extractTarAuto(archive, wineDir, null);
                flattenIfSingleNestedDir(wineDir, "bin");
                // Also apply proton's bundled prefixPack.txz if present
                File prefixPack = new File(wineDir, "prefixPack.txz");
                if (prefixPack.isFile()) {
                    String first = TarExtractor.firstEntryName(prefixPack);
                    File target = (first != null && first.startsWith(".wine/")) ? xuserHome : prefixDir;
                    TarExtractor.extractTarAuto(prefixPack, target, null);
                }
                break;
            case "fexcore": {
                File fexDir = new File(imageFs, "opt/fexcore");
                fexDir.mkdirs();
                TarExtractor.extractTarAuto(archive, fexDir, null);
                break;
            }
            case "turnip_v27": {
                File drvDir = new File(usrDir, "lib/turnip_v27");
                drvDir.mkdirs();
                TarExtractor.extractZip(archive, drvDir, null);
                File so = findFileRecursive(drvDir, ".so");
                if (so != null) {
                    try (FileWriter fw = new FileWriter(new File(drvDir, ".lib_name"))) {
                        fw.write(so.getName());
                    }
                }
                break;
            }
            default:
                TarExtractor.extractTarAuto(archive, imageFs, null);
                break;
        }
    }

    private void installBundledTurnip840(File imageFs) throws IOException {
        File dstSo = new File(imageFs, "usr/lib/" + RuntimeManifest.BUNDLED_TURNIP_840_NAME);
        dstSo.getParentFile().mkdirs();
        try (InputStream in = context.getAssets().open(RuntimeManifest.BUNDLED_TURNIP_840_ASSET);
             OutputStream out = new FileOutputStream(dstSo)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        TarExtractor.chmodExec(dstSo);
    }

    private void wirePrefixAndSymlinks(File imageFs, File gameDir, File savesDir) {
        File sys32 = new File(imageFs, "home/xuser/.wine/drive_c/windows/system32");
        sys32.mkdirs();

        // Copy FEXCore WoW64 DLLs into system32 so Wine loads HODLL=libwow64fex.dll cleanly
        File fexDir = new File(imageFs, "opt/fexcore");
        for (String dll : new String[]{"libwow64fex.dll", "libarm64ecfex.dll"}) {
            File found = findFileExact(fexDir, dll);
            if (found != null) {
                try {
                    copyFile(found, new File(sys32, dll));
                    PocketBrosApp.log("Installed FEXCore DLL: " + dll);
                } catch (IOException e) {
                    PocketBrosApp.log("Failed to copy " + dll + ": " + e.getMessage());
                }
            }
        }

        // Also copy any runtime DLLs bundled inside Proton's lib/wine/aarch64-windows
        wireDriveSymlinks(imageFs, gameDir, savesDir);
    }

    private static void wireDriveSymlinks(File imageFs, File gameDir, File savesDir) {
        File dosDevices = new File(imageFs, "home/xuser/.wine/dosdevices");
        dosDevices.mkdirs();
        File cLink = new File(dosDevices, "c:");
        if (!cLink.exists() && !isSymlink(cLink)) {
            replaceSymlink(cLink, "../drive_c");
        }
        replaceSymlink(new File(dosDevices, "d:"), gameDir.getAbsolutePath());
        File zLink = new File(dosDevices, "z:");
        if (!zLink.exists() && !isSymlink(zLink)) {
            replaceSymlink(zLink, "/");
        }

        File docsDir = new File(imageFs, "home/xuser/.wine/drive_c/users/xuser/Documents");
        docsDir.mkdirs();
        new File(savesDir, "savegames").mkdirs();
        File bbDocs = new File(docsDir, "Battle Brothers");
        if (bbDocs.isDirectory() && !isSymlink(bbDocs)) {
            // Preserve existing files if already a real dir before relinking
            File[] existing = bbDocs.listFiles();
            if (existing != null) {
                for (File f : existing) {
                    File dst = new File(savesDir, f.getName());
                    if (!dst.exists()) f.renameTo(dst);
                }
            }
            deleteRecursive(bbDocs);
        }
        replaceSymlink(bbDocs, savesDir.getAbsolutePath());
    }

    private static void ensureImageFsDirs(File imageFs) {
        String[] dirs = {
                "usr/tmp/.X11-unix",
                "usr/tmp/.sysvshm",
                "usr/share/vulkan/icd.d",
                "usr/lib",
                "usr/bin",
                "opt",
                "home/xuser/.wine/drive_c/windows/system32"
        };
        for (String d : dirs) new File(imageFs, d).mkdirs();
    }

    private static void writeIcdJson(File icdFile, String libraryPath) throws IOException {
        icdFile.getParentFile().mkdirs();
        String json = "{\n"
                + "  \"file_format_version\": \"1.0.0\",\n"
                + "  \"ICD\": {\n"
                + "    \"library_path\": \"" + libraryPath + "\",\n"
                + "    \"api_version\": \"1.3.0\"\n"
                + "  }\n"
                + "}\n";
        try (FileWriter fw = new FileWriter(icdFile)) {
            fw.write(json);
        }
    }

    private static void chmodWineBinaries(File wineDir) {
        File bin = new File(wineDir, "bin");
        File[] files = bin.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isFile()) TarExtractor.chmodExec(f);
        }
    }

    private void flattenIfSingleNestedDir(File root, String expectedSubdir) {
        if (new File(root, expectedSubdir).isDirectory()) return;
        File[] children = root.listFiles();
        if (children == null) return;
        for (File c : children) {
            if (c.isDirectory() && new File(c, expectedSubdir).isDirectory()) {
                File[] inner = c.listFiles();
                if (inner != null) {
                    for (File item : inner) {
                        item.renameTo(new File(root, item.getName()));
                    }
                }
                c.delete();
                return;
            }
        }
    }

    private interface DownloadProgress {
        void onProgress(long read, long total);
    }

    private void downloadFile(String url, File dest, DownloadProgress progress) throws IOException {
        dest.getParentFile().mkdirs();
        File tmp = new File(dest.getParentFile(), dest.getName() + ".part");
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", "PocketBros/0.1")
                .build();
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                throw new IOException("HTTP " + resp.code() + " downloading " + url);
            }
            long total = resp.body().contentLength();
            try (InputStream in = new BufferedInputStream(resp.body().byteStream(), 65536);
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                long read = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    checkCancel();
                    out.write(buf, 0, n);
                    read += n;
                    if (progress != null) progress.onProgress(read, total);
                }
            }
        }
        if (dest.exists()) dest.delete();
        if (!tmp.renameTo(dest)) {
            throw new IOException("Failed to move " + tmp + " to " + dest);
        }
    }

    private void checkCancel() throws IOException {
        if (cancelled) throw new IOException("Installation cancelled");
    }

    private static void report(ProgressCallback cb, int pct, String status, String detail) {
        if (cb != null) cb.onStep(Math.max(0, Math.min(100, pct)), status, detail);
    }

    private static File findFileExact(File dir, String name) {
        if (dir == null || !dir.isDirectory()) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (f.isFile() && f.getName().equalsIgnoreCase(name)) return f;
            if (f.isDirectory()) {
                File sub = findFileExact(f, name);
                if (sub != null) return sub;
            }
        }
        return null;
    }

    private static File findFileRecursive(File dir, String suffix) {
        if (dir == null || !dir.isDirectory()) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(suffix)) return f;
            if (f.isDirectory()) {
                File sub = findFileRecursive(f, suffix);
                if (sub != null) return sub;
            }
        }
        return null;
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }

    private static void replaceSymlink(File link, String targetPath) {
        try {
            Os.remove(link.getAbsolutePath());
        } catch (ErrnoException ignored) {}
        try {
            Os.symlink(targetPath, link.getAbsolutePath());
        } catch (ErrnoException e) {
            PocketBrosApp.log("Symlink failed " + link + " -> " + targetPath + ": " + e.getMessage());
        }
    }

    private static boolean isSymlink(File f) {
        try {
            return !f.getAbsolutePath().equals(f.getCanonicalPath());
        } catch (IOException e) {
            return false;
        }
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        f.delete();
    }

    private static String formatMb(long bytes) {
        if (bytes <= 0) return "? MB";
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
