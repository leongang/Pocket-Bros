package com.pocketbros.runtime;

import android.system.ErrnoException;
import android.system.Os;

import com.github.luben.zstd.ZstdInputStream;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Extracts {@code .txz}, {@code .tzst}, {@code .wcp} (auto-detecting XZ vs ZSTD magic bytes),
 * and {@code .zip} archives safely with symlink + Unix permission preservation.
 */
public final class TarExtractor {

    private TarExtractor() {}

    public interface EntryCallback {
        void onEntry(String name);
    }

    public static String firstEntryName(File archive) throws IOException {
        try (InputStream raw = new BufferedInputStream(new FileInputStream(archive), 65536)) {
            InputStream decompressed = wrapDecompressor(raw, archive.getName());
            try (TarArchiveInputStream tis = new TarArchiveInputStream(decompressed)) {
                TarArchiveEntry entry;
                while ((entry = tis.getNextEntry()) != null) {
                    String name = sanitizeEntryName(entry.getName());
                    if (name != null && !name.isEmpty()) return name;
                }
            }
        }
        return null;
    }

    public static void extractTarAuto(File archive, File destDir, EntryCallback cb) throws IOException {
        destDir.mkdirs();
        String destCanonical = destDir.getCanonicalPath();
        try (InputStream raw = new BufferedInputStream(new FileInputStream(archive), 65536)) {
            InputStream decompressed = wrapDecompressor(raw, archive.getName());
            try (TarArchiveInputStream tis = new TarArchiveInputStream(decompressed)) {
                TarArchiveEntry entry;
                byte[] buf = new byte[65536];
                while ((entry = tis.getNextEntry()) != null) {
                    String name = sanitizeEntryName(entry.getName());
                    if (name == null || name.isEmpty()) continue;

                    File out = new File(destDir, name);
                    ensureInside(destCanonical, out);

                    if (cb != null) cb.onEntry(name);

                    if (entry.isDirectory()) {
                        out.mkdirs();
                        chmodQuiet(out, entry.getMode());
                    } else if (entry.isSymbolicLink()) {
                        out.getParentFile().mkdirs();
                        if (out.exists() || isSymlink(out)) {
                            out.delete();
                        }
                        try {
                            Os.symlink(entry.getLinkName(), out.getAbsolutePath());
                        } catch (ErrnoException e) {
                            // Ignore transient symlink errors on existing target
                        }
                    } else if (entry.isLink()) {
                        File target = new File(destDir, sanitizeEntryName(entry.getLinkName()));
                        out.getParentFile().mkdirs();
                        if (out.exists()) out.delete();
                        try {
                            Os.link(target.getAbsolutePath(), out.getAbsolutePath());
                        } catch (ErrnoException e) {
                            copyFile(target, out);
                        }
                    } else if (entry.isFile()) {
                        out.getParentFile().mkdirs();
                        if (out.exists() || isSymlink(out)) out.delete();
                        try (OutputStream os = new FileOutputStream(out)) {
                            int n;
                            while ((n = tis.read(buf)) != -1) {
                                os.write(buf, 0, n);
                            }
                        }
                        chmodQuiet(out, entry.getMode());
                    }
                }
            }
        }
    }

    public static void extractZip(File zipFile, File destDir, EntryCallback cb) throws IOException {
        destDir.mkdirs();
        String destCanonical = destDir.getCanonicalPath();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zipFile), 65536))) {
            ZipEntry entry;
            byte[] buf = new byte[65536];
            while ((entry = zis.getNextEntry()) != null) {
                String name = sanitizeEntryName(entry.getName());
                if (name == null || name.isEmpty()) continue;
                File out = new File(destDir, name);
                ensureInside(destCanonical, out);
                if (cb != null) cb.onEntry(name);
                if (entry.isDirectory()) {
                    out.mkdirs();
                } else {
                    out.getParentFile().mkdirs();
                    try (OutputStream os = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) != -1) {
                            os.write(buf, 0, n);
                        }
                    }
                }
                zis.closeEntry();
            }
        }
    }

    private static InputStream wrapDecompressor(InputStream buffered, String name) throws IOException {
        buffered.mark(8);
        byte[] magic = new byte[6];
        int read = buffered.read(magic);
        buffered.reset();
        if (read >= 6
                && (magic[0] & 0xFF) == 0xFD
                && magic[1] == '7' && magic[2] == 'z'
                && magic[3] == 'X' && magic[4] == 'Z'
                && magic[5] == 0x00) {
            return new XZCompressorInputStream(buffered, true);
        }
        if (read >= 4
                && (magic[0] & 0xFF) == 0x28
                && (magic[1] & 0xFF) == 0xB5
                && (magic[2] & 0xFF) == 0x2F
                && (magic[3] & 0xFF) == 0xFD) {
            return new ZstdInputStream(buffered);
        }
        String lower = name.toLowerCase();
        if (lower.endsWith(".txz") || lower.endsWith(".xz")) {
            return new XZCompressorInputStream(buffered, true);
        }
        if (lower.endsWith(".tzst") || lower.endsWith(".zst") || lower.endsWith(".wcp")) {
            return new ZstdInputStream(buffered);
        }
        return buffered;
    }

    private static String sanitizeEntryName(String raw) {
        if (raw == null) return null;
        String s = raw.replace('\\', '/');
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        if (s.equals(".") || s.isEmpty()) return null;
        if (s.contains("../") || s.equals("..")) return null;
        String base = s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
        int slash = base.lastIndexOf('/');
        String fileName = slash >= 0 ? base.substring(slash + 1) : base;
        if (fileName.startsWith("._") || "__MACOSX".equals(fileName) || s.startsWith("__MACOSX/")) {
            return null;
        }
        return s;
    }

    private static void ensureInside(String destCanonical, File out) throws IOException {
        // Use absolute lexical check to avoid following intentional symlinks inside imagefs
        String outAbs = out.toPath().normalize().toFile().getAbsolutePath();
        if (!outAbs.equals(destCanonical) && !outAbs.startsWith(destCanonical + File.separator)) {
            throw new IOException("Blocked path traversal entry: " + outAbs);
        }
    }

    private static boolean isSymlink(File f) {
        try {
            return !f.getAbsolutePath().equals(f.getCanonicalPath());
        } catch (IOException e) {
            return false;
        }
    }

    private static void chmodQuiet(File f, int mode) {
        if (mode <= 0) return;
        try {
            Os.chmod(f.getAbsolutePath(), mode & 07777);
        } catch (ErrnoException ignored) {}
    }

    public static void chmodExec(File f) {
        try {
            Os.chmod(f.getAbsolutePath(), 0755);
        } catch (ErrnoException ignored) {}
    }

    private static void copyFile(File src, File dst) throws IOException {
        if (!src.isFile()) return;
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }
}
