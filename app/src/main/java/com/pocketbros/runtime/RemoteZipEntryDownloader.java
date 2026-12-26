package com.pocketbros.runtime;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Downloads a single entry from a remote ZIP/APK using HTTP Range requests so we only transfer
 * the target entry (e.g. {@code assets/imagefs.txz}) instead of a 600 MB APK.
 */
public final class RemoteZipEntryDownloader {

    public interface ProgressListener {
        void onProgress(long bytesRead, long totalBytes);
    }

    public static final class ZipEntryInfo {
        public final String name;
        public final int compressionMethod; // 0=STORED, 8=DEFLATED
        public final long compressedSize;
        public final long uncompressedSize;
        public final long localHeaderOffset;

        public ZipEntryInfo(String name, int compressionMethod, long compressedSize,
                            long uncompressedSize, long localHeaderOffset) {
            this.name = name;
            this.compressionMethod = compressionMethod;
            this.compressedSize = compressedSize;
            this.uncompressedSize = uncompressedSize;
            this.localHeaderOffset = localHeaderOffset;
        }
    }

    public static final class CentralDirLocator {
        public final long cdSize;
        public final long cdOffset;

        public CentralDirLocator(long cdSize, long cdOffset) {
            this.cdSize = cdSize;
            this.cdOffset = cdOffset;
        }
    }

    private static final int EOCD_SIG = 0x06054b50;
    private static final int CD_SIG = 0x02014b50;
    private static final int LFH_SIG = 0x04034b50;
    private static final int MAX_EOCD_SEARCH = 65536 + 22;

    private RemoteZipEntryDownloader() {}

    /**
     * Parses the End of Central Directory (EOCD) record from a tail buffer of a ZIP file.
     */
    public static CentralDirLocator parseEocd(byte[] tail) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = tail.length - 22; i >= 0; i--) {
            if (buf.getInt(i) == EOCD_SIG) {
                int commentLen = buf.getShort(i + 20) & 0xFFFF;
                if (i + 22 + commentLen <= tail.length) {
                    long cdSize = buf.getInt(i + 12) & 0xFFFFFFFFL;
                    long cdOffset = buf.getInt(i + 16) & 0xFFFFFFFFL;
                    if (cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
                        throw new IOException("ZIP64 is not supported");
                    }
                    return new CentralDirLocator(cdSize, cdOffset);
                }
            }
        }
        throw new IOException("ZIP End of Central Directory not found");
    }

    /**
     * Scans a Central Directory byte buffer for {@code targetEntryName}.
     */
    public static ZipEntryInfo findEntry(byte[] centralDir, String targetEntryName) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(centralDir).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 0;
        while (pos + 46 <= centralDir.length) {
            int sig = buf.getInt(pos);
            if (sig != CD_SIG) break;
            int method = buf.getShort(pos + 10) & 0xFFFF;
            long compSize = buf.getInt(pos + 20) & 0xFFFFFFFFL;
            long uncompSize = buf.getInt(pos + 24) & 0xFFFFFFFFL;
            int nameLen = buf.getShort(pos + 28) & 0xFFFF;
            int extraLen = buf.getShort(pos + 30) & 0xFFFF;
            int commentLen = buf.getShort(pos + 32) & 0xFFFF;
            long localHeaderOffset = buf.getInt(pos + 42) & 0xFFFFFFFFL;
            if (pos + 46 + nameLen > centralDir.length) {
                throw new IOException("Truncated Central Directory entry");
            }
            String name = new String(centralDir, pos + 46, nameLen, StandardCharsets.UTF_8);
            if (targetEntryName.equals(name)) {
                return new ZipEntryInfo(name, method, compSize, uncompSize, localHeaderOffset);
            }
            pos += 46 + nameLen + extraLen + commentLen;
        }
        throw new IOException("Entry not found in remote ZIP: " + targetEntryName);
    }

    /**
     * Computes the exact byte offset where the entry's compressed payload begins,
     * given the 30-byte fixed local file header.
     */
    public static long computeDataOffset(byte[] localHeader30, long localHeaderOffset) throws IOException {
        if (localHeader30.length < 30) throw new IOException("Short local file header");
        ByteBuffer buf = ByteBuffer.wrap(localHeader30).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.getInt(0) != LFH_SIG) {
            throw new IOException("Invalid local file header signature");
        }
        int nameLen = buf.getShort(26) & 0xFFFF;
        int extraLen = buf.getShort(28) & 0xFFFF;
        return localHeaderOffset + 30L + nameLen + extraLen;
    }

    public static void downloadEntry(OkHttpClient client, String url, String entryName,
                                     File destFile, ProgressListener listener) throws IOException {
        long fileSize = fetchContentLength(client, url);
        if (fileSize <= 22) {
            throw new IOException("Remote file too small or length unknown: " + fileSize);
        }

        long tailStart = Math.max(0L, fileSize - MAX_EOCD_SEARCH);
        byte[] tail = fetchRange(client, url, tailStart, fileSize - 1);
        CentralDirLocator loc = parseEocd(tail);

        byte[] centralDir = fetchRange(client, url, loc.cdOffset, loc.cdOffset + loc.cdSize - 1);
        ZipEntryInfo entry = findEntry(centralDir, entryName);

        byte[] lfh = fetchRange(client, url, entry.localHeaderOffset, entry.localHeaderOffset + 29);
        long dataStart = computeDataOffset(lfh, entry.localHeaderOffset);
        long dataEnd = dataStart + entry.compressedSize - 1;

        File tmp = new File(destFile.getParentFile(), destFile.getName() + ".part");
        tmp.getParentFile().mkdirs();

        Request req = new Request.Builder()
                .url(url)
                .header("Range", "bytes=" + dataStart + "-" + dataEnd)
                .header("User-Agent", "PocketBros/0.1")
                .build();

        try (Response resp = client.newCall(req).execute()) {
            if (resp.code() != 206 && resp.code() != 200) {
                throw new IOException("Unexpected HTTP status " + resp.code() + " fetching entry");
            }
            if (resp.body() == null) throw new IOException("Empty response body");
            if (resp.code() == 200) {
                throw new IOException("Server ignored Range header for " + url);
            }

            InputStream raw = new BufferedInputStream(resp.body().byteStream(), 65536);
            InputStream decoded;
            Inflater inflater = null;
            if (entry.compressionMethod == 0) {
                decoded = raw;
            } else if (entry.compressionMethod == 8) {
                inflater = new Inflater(true);
                decoded = new InflaterInputStream(raw, inflater, 65536);
            } else {
                throw new IOException("Unsupported ZIP compression method: " + entry.compressionMethod);
            }

            try (OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                long total = 0;
                int n;
                while ((n = decoded.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    total += n;
                    if (listener != null) listener.onProgress(total, entry.uncompressedSize);
                }
            } finally {
                if (inflater != null) inflater.end();
            }
        }

        if (destFile.exists()) destFile.delete();
        if (!tmp.renameTo(destFile)) {
            throw new IOException("Failed to rename " + tmp + " to " + destFile);
        }
    }

    /**
     * Convenience helper for unit testing extraction logic on an in-memory ZIP byte array.
     */
    public static byte[] extractEntryFromBytes(byte[] zipBytes, String entryName) throws IOException {
        int tailStart = Math.max(0, zipBytes.length - MAX_EOCD_SEARCH);
        byte[] tail = new byte[zipBytes.length - tailStart];
        System.arraycopy(zipBytes, tailStart, tail, 0, tail.length);
        CentralDirLocator loc = parseEocd(tail);

        byte[] cd = new byte[(int) loc.cdSize];
        System.arraycopy(zipBytes, (int) loc.cdOffset, cd, 0, cd.length);
        ZipEntryInfo entry = findEntry(cd, entryName);

        byte[] lfh = new byte[30];
        System.arraycopy(zipBytes, (int) entry.localHeaderOffset, lfh, 0, 30);
        int dataStart = (int) computeDataOffset(lfh, entry.localHeaderOffset);

        InputStream raw = new ByteArrayInputStream(zipBytes, dataStart, (int) entry.compressedSize);
        if (entry.compressionMethod == 0) {
            return raw.readAllBytes();
        }
        Inflater inflater = new Inflater(true);
        try (InflaterInputStream iis = new InflaterInputStream(raw, inflater)) {
            return iis.readAllBytes();
        } finally {
            inflater.end();
        }
    }

    private static long fetchContentLength(OkHttpClient client, String url) throws IOException {
        Request head = new Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "PocketBros/0.1")
                .build();
        try (Response resp = client.newCall(head).execute()) {
            if (!resp.isSuccessful()) {
                throw new IOException("HEAD failed (" + resp.code() + ") for " + url);
            }
            String cl = resp.header("Content-Length");
            if (cl != null) {
                try {
                    return Long.parseLong(cl.trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        // Fallback: request bytes=0-0 and parse Content-Range total size
        Request probe = new Request.Builder()
                .url(url)
                .header("Range", "bytes=0-0")
                .header("User-Agent", "PocketBros/0.1")
                .build();
        try (Response resp = client.newCall(probe).execute()) {
            String cr = resp.header("Content-Range");
            if (cr != null && cr.contains("/")) {
                String total = cr.substring(cr.lastIndexOf('/') + 1).trim();
                return Long.parseLong(total);
            }
            throw new IOException("Could not determine Content-Length for " + url);
        }
    }

    private static byte[] fetchRange(OkHttpClient client, String url, long start, long end) throws IOException {
        Request req = new Request.Builder()
                .url(url)
                .header("Range", "bytes=" + start + "-" + end)
                .header("User-Agent", "PocketBros/0.1")
                .build();
        try (Response resp = client.newCall(req).execute()) {
            if (resp.code() != 206) {
                throw new IOException("Range request failed (" + resp.code() + ") for " + url);
            }
            if (resp.body() == null) throw new IOException("Empty range body");
            return resp.body().bytes();
        }
    }
}
