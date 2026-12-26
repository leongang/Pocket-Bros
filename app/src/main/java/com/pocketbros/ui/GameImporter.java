package com.pocketbros.ui;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Imports Battle Brothers game files from a user-selected ZIP or SAF folder tree into
 * {@code files/game/}, stripping an optional single wrapper directory (e.g. {@code Battle Brothers/}).
 */
public final class GameImporter {

    public interface Callback {
        void onProgress(String message);
    }

    private GameImporter() {}

    public static void importFromZip(Context ctx, Uri zipUri, File gameDir, Callback cb) throws IOException {
        gameDir.mkdirs();
        String gameCanonical = gameDir.getCanonicalPath();
        byte[] buf = new byte[65536];
        int count = 0;

        try (InputStream raw = ctx.getContentResolver().openInputStream(zipUri)) {
            if (raw == null) throw new IOException("Cannot open selected ZIP");
            try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(raw, 65536))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    String name = normalizeGameRelativePath(entry.getName());
                    if (name == null) { zis.closeEntry(); continue; }

                    File out = new File(gameDir, name);
                    String outAbs = out.toPath().normalize().toFile().getAbsolutePath();
                    if (!outAbs.startsWith(gameCanonical + File.separator)) {
                        zis.closeEntry();
                        continue;
                    }
                    if (entry.isDirectory()) {
                        out.mkdirs();
                    } else {
                        out.getParentFile().mkdirs();
                        try (OutputStream os = new FileOutputStream(out)) {
                            int n;
                            while ((n = zis.read(buf)) != -1) os.write(buf, 0, n);
                        }
                        count++;
                        if (cb != null && (count % 10 == 0 || name.endsWith(".dat") || name.endsWith(".exe"))) {
                            cb.onProgress("Imported " + count + " files: " + name);
                        }
                    }
                    zis.closeEntry();
                }
            }
        }
        if (count == 0) throw new IOException("No Battle Brothers files found in ZIP");
    }

    public static void importFromTree(Context ctx, Uri treeUri, File gameDir, Callback cb) throws IOException {
        String docId = DocumentsContract.getTreeDocumentId(treeUri);
        int[] count = {0};
        copyTreeRecursive(ctx, treeUri, docId, "", gameDir, count, cb);
        if (count[0] == 0) throw new IOException("No files found in selected folder");
    }

    private static void copyTreeRecursive(Context ctx, Uri treeUri, String parentDocId,
                                          String relPrefix, File gameDir, int[] count, Callback cb) throws IOException {
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        String[] projection = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        try (android.database.Cursor c = ctx.getContentResolver().query(childrenUri, projection, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                String rel = relPrefix.isEmpty() ? name : relPrefix + "/" + name;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    copyTreeRecursive(ctx, treeUri, id, rel, gameDir, count, cb);
                } else {
                    String normalized = normalizeGameRelativePath(rel);
                    if (normalized == null) continue;
                    File out = new File(gameDir, normalized);
                    out.getParentFile().mkdirs();
                    Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id);
                    try (InputStream in = ctx.getContentResolver().openInputStream(docUri);
                         OutputStream outS = new FileOutputStream(out)) {
                        if (in == null) continue;
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) != -1) outS.write(buf, 0, n);
                    }
                    count[0]++;
                    if (cb != null) cb.onProgress("Imported " + count[0] + ": " + normalized);
                }
            }
        }
    }

    private static String normalizeGameRelativePath(String raw) {
        if (raw == null) return null;
        String s = raw.replace('\\', '/');
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        // Strip leading wrapper folder if win32/, data/, or cursors/ appears inside it
        for (String marker : new String[]{"win32/", "data/", "cursors/"}) {
            int idx = s.toLowerCase().indexOf(marker);
            if (idx > 0 && s.charAt(idx - 1) == '/') {
                s = s.substring(idx);
                break;
            }
        }
        String lower = s.toLowerCase();
        if (lower.startsWith("win32/") || lower.startsWith("data/") || lower.startsWith("cursors/")) {
            return s;
        }
        return null;
    }
}
