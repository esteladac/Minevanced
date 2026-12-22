package dev.esteladac.minevanced.plugin.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChecksumsTest {
    @TempDir
    Path tempDir;

    @Test
    void computesSha256OfFile() throws Exception {
        Path file = tempDir.resolve("file.txt");
        Files.writeString(file, "hello", StandardCharsets.UTF_8);
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
                Checksums.sha256Hex(file));
    }

    @Test
    void parsesChecksumFilesAndAssetDigests() {
        String hash = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";
        assertEquals(hash, Checksums.parseSha256Text(hash + "  Minevanced-1.0.0.jar\n"));
        assertEquals(hash, Checksums.normalizeDigestHeader("sha256:" + hash.toUpperCase()));
        assertThrows(IllegalArgumentException.class, () -> Checksums.parseSha256Text("not-a-hash"));
        assertThrows(IllegalArgumentException.class, () -> Checksums.normalizeDigestHeader("md5:abc"));
    }
}
