package dev.esteladac.minevanced.plugin.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JarValidatorTest {
    @TempDir
    Path tempDir;

    @Test
    void readsValidMinevancedJar() throws Exception {
        Path jar = createJar("Minevanced", "0.1.0", "1", true);
        JarInfo info = JarValidator.readInfo(jar);
        assertEquals("0.1.0", info.version().toString());
        assertEquals(1, info.coreApi());
    }

    @Test
    void rejectsInvalidMinevancedJar() throws Exception {
        Path wrongPlugin = createJar("OtherPlugin", "0.1.0", "1", true);
        assertThrows(IOException.class, () -> JarValidator.readInfo(wrongPlugin));

        Path missingCore = createJar("Minevanced", "0.1.0", "1", false);
        assertThrows(IOException.class, () -> JarValidator.readInfo(missingCore));

        Path missingFile = tempDir.resolve("missing.jar");
        assertThrows(IOException.class, () -> JarValidator.readInfo(missingFile));
    }

    private Path createJar(String pluginName, String version, String coreApi, boolean withCoreClass)
            throws Exception {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.putValue("Manifest-Version", "1.0");
        attributes.putValue("Minevanced-Plugin", pluginName);
        attributes.putValue("Minevanced-Version", version);
        attributes.putValue("Minevanced-Core-Api", coreApi);

        Path jar = tempDir.resolve("test-" + System.nanoTime() + ".jar");
        try (OutputStream output = Files.newOutputStream(jar);
             JarOutputStream jarOutput = new JarOutputStream(output, manifest)) {
            jarOutput.putNextEntry(new JarEntry("plugin.yml"));
            jarOutput.write("name: Minevanced\n".getBytes(StandardCharsets.UTF_8));
            jarOutput.closeEntry();
            if (withCoreClass) {
                jarOutput.putNextEntry(new JarEntry("dev/esteladac/minevanced/core/MinevancedCoreImpl.class"));
                jarOutput.write(new byte[] {0});
                jarOutput.closeEntry();
            }
        }
        return jar;
    }
}
