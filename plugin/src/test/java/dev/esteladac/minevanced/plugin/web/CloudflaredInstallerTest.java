package dev.esteladac.minevanced.plugin.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CloudflaredInstallerTest {
    private static final Logger LOGGER = Logger.getLogger("CloudflaredInstallerTest");
    private static final String TAG = "2026.12.2";
    private static final String SHA = "758796d8fdea3c095a6899865e50a7a80b99d12d63a6e0e881ac14dcb1da51c2";

    @TempDir
    Path tempDir;

    @Test
    void selectsOfficialAssetForPlatform() {
        assertEquals("cloudflared-linux-amd64", CloudflaredInstaller.assetNameFor("Linux", "amd64").orElseThrow());
        assertEquals("cloudflared-linux-amd64", CloudflaredInstaller.assetNameFor("Linux", "x86_64").orElseThrow());
        assertEquals("cloudflared-linux-arm64", CloudflaredInstaller.assetNameFor("Linux", "aarch64").orElseThrow());
        assertEquals("cloudflared-linux-arm", CloudflaredInstaller.assetNameFor("Linux", "arm").orElseThrow());
        assertEquals("cloudflared-linux-386", CloudflaredInstaller.assetNameFor("Linux", "i386").orElseThrow());
        assertEquals("cloudflared-windows-amd64.exe", CloudflaredInstaller.assetNameFor("Windows 11", "amd64").orElseThrow());
        assertEquals("cloudflared-windows-386.exe", CloudflaredInstaller.assetNameFor("Windows 10", "x86").orElseThrow());
        assertEquals("cloudflared-darwin-amd64.tgz", CloudflaredInstaller.assetNameFor("Mac OS X", "x86_64").orElseThrow());
        assertEquals("cloudflared-darwin-arm64.tgz", CloudflaredInstaller.assetNameFor("Mac OS X", "aarch64").orElseThrow());
        assertTrue(CloudflaredInstaller.assetNameFor("FreeBSD", "amd64").isEmpty());
        assertTrue(CloudflaredInstaller.assetNameFor("Windows 11", "aarch64").isEmpty());
    }

    @Test
    void parsesReleaseWithDigestAndRejectsUnsafeReleases() throws Exception {
        String json = releaseJson("cloudflared-linux-amd64", "sha256:" + SHA);
        CloudflaredInstaller.ReleaseAsset asset = CloudflaredInstaller.parseRelease(json, "Linux", "amd64");
        assertEquals(TAG, asset.tag());
        assertEquals("cloudflared-linux-amd64", asset.assetName());
        assertEquals("https://example.invalid/cloudflared", asset.downloadUrl());
        assertEquals(SHA, asset.sha256());
        assertEquals(40_733_367L, asset.size());

        String noDigest = releaseJson("cloudflared-linux-amd64", null);
        assertThrows(WebException.class, () -> CloudflaredInstaller.parseRelease(noDigest, "Linux", "amd64"));

        String wrongPlatform = releaseJson("cloudflared-linux-amd64", "sha256:" + SHA);
        assertThrows(WebException.class, () -> CloudflaredInstaller.parseRelease(wrongPlatform, "Windows 11", "amd64"));
        assertThrows(WebException.class, () -> CloudflaredInstaller.parseRelease(wrongPlatform, "FreeBSD", "amd64"));
    }

    @Test
    void reusesConfiguredOrManagedExecutableWithoutNetwork() throws Exception {
        CloudflaredInstaller installer = new CloudflaredInstaller(tempDir, LOGGER, "Linux", "amd64");

        Path custom = tempDir.resolve("custom-cloudflared");
        Files.writeString(custom, "#!/bin/sh\n");
        custom.toFile().setExecutable(true);
        assertEquals(custom.toAbsolutePath(), installer.resolveExecutable(custom.toString(), false));

        Path managed = installer.managedBinaryPath();
        Files.createDirectories(managed.getParent());
        Files.writeString(managed, "#!/bin/sh\n");
        assertTrue(Files.isRegularFile(managed));
        Path resolved = installer.resolveExecutable("auto", false);
        assertEquals(managed, resolved);
        assertTrue(Files.isExecutable(resolved));
    }

    @Test
    void failsWhenBinaryMissingAndAutoDownloadDisabled() {
        CloudflaredInstaller installer = new CloudflaredInstaller(tempDir, LOGGER, "Linux", "amd64");
        WebException exception = assertThrows(WebException.class,
                () -> installer.resolveExecutable("definitely-not-a-cloudflared-binary-xyz", false));
        assertTrue(exception.getMessage().contains("auto-download"));
    }

    @Test
    void extractsCloudflaredBinaryFromTarGzArchive() throws Exception {
        byte[] payload = "fake-cloudflared-binary".getBytes(StandardCharsets.UTF_8);
        Path archive = tempDir.resolve("cloudflared.tgz");
        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(archive))) {
            gzip.write(tarHeader("cloudflared", payload.length));
            gzip.write(payload);
            gzip.write(new byte[padding(payload.length)]);
            gzip.write(new byte[1024]);
        }

        Path extracted = tempDir.resolve("cloudflared");
        CloudflaredInstaller.extractCloudflaredFromTarGz(archive, extracted);
        assertArrayEquals(payload, Files.readAllBytes(extracted));
    }

    @Test
    void rejectsArchiveWithoutCloudflaredBinary() throws Exception {
        Path archive = tempDir.resolve("empty.tgz");
        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(archive))) {
            gzip.write(tarHeader("other-file", 0));
            gzip.write(new byte[1024]);
        }
        assertThrows(IOException.class,
                () -> CloudflaredInstaller.extractCloudflaredFromTarGz(archive, tempDir.resolve("out")));
    }

    private static String releaseJson(String assetName, String digest) {
        String digestField = digest == null ? "" : ",\n        \"digest\": \"" + digest + "\"";
        return """
                {
                  "tag_name": "%s",
                  "assets": [
                    {
                      "name": "some-other-asset",
                      "browser_download_url": "https://example.invalid/other",
                      "size": 10,
                      "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
                    },
                    {
                      "name": "%s",
                      "browser_download_url": "https://example.invalid/cloudflared",
                      "size": 40733367%s
                    }
                  ]
                }
                """.formatted(TAG, assetName, digestField);
    }

    private static byte[] tarHeader(String name, int size) {
        byte[] header = new byte[512];
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(nameBytes, 0, header, 0, Math.min(nameBytes.length, 100));
        writeAscii(header, 100, "0000755");
        writeAscii(header, 108, "0000000");
        writeAscii(header, 116, "0000000");
        writeAscii(header, 124, String.format("%011o", size));
        writeAscii(header, 136, "00000000000");
        header[156] = '0';
        writeAscii(header, 257, "ustar");
        header[263] = '0';
        header[264] = '0';
        return header;
    }

    private static void writeAscii(byte[] target, int offset, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(bytes, 0, target, offset, bytes.length);
    }

    private static int padding(int size) {
        int remainder = size % 512;
        return remainder == 0 ? 0 : 512 - remainder;
    }
}
