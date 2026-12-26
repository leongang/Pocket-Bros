package com.pocketbros;

import com.pocketbros.runtime.RemoteZipEntryDownloader;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class RemoteZipEntryDownloaderTest {

    @Test
    public void extractsDeflatedSingleEntryFromZip() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] payload = "Battle Brothers Bionic imagefs test payload! 1234567890".getBytes(StandardCharsets.UTF_8);
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zos.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("assets/imagefs.txz"));
            zos.write(payload);
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("classes.dex"));
            zos.write(new byte[]{1, 2, 3, 4});
            zos.closeEntry();
        }
        byte[] extracted = RemoteZipEntryDownloader.extractEntryFromBytes(baos.toByteArray(), "assets/imagefs.txz");
        assertArrayEquals(payload, extracted);
    }

    @Test
    public void extractsStoredSingleEntryFromZip() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] payload = "STORED_TEST_BYTES".getBytes(StandardCharsets.UTF_8);
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            ZipEntry e = new ZipEntry("assets/imagefs.txz");
            e.setMethod(ZipEntry.STORED);
            e.setSize(payload.length);
            e.setCompressedSize(payload.length);
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(payload);
            e.setCrc(crc.getValue());
            zos.putNextEntry(e);
            zos.write(payload);
            zos.closeEntry();
        }
        byte[] extracted = RemoteZipEntryDownloader.extractEntryFromBytes(baos.toByteArray(), "assets/imagefs.txz");
        assertEquals("STORED_TEST_BYTES", new String(extracted, StandardCharsets.UTF_8));
    }
}
