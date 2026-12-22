package dev.esteladac.minevanced.plugin.update;

import dev.esteladac.minevanced.api.CoreApi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Validates a Minevanced plugin jar before it is loaded or installed.
 */
public final class JarValidator {
    private JarValidator() {
    }

    public static JarInfo readInfo(Path jar) throws IOException {
        if (jar == null || !Files.isRegularFile(jar)) {
            throw new IOException("Jar file not found: " + jar);
        }
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Manifest manifest = jarFile.getManifest();
            if (manifest == null) {
                throw new IOException("Missing manifest in " + jar.getFileName());
            }
            Attributes attributes = manifest.getMainAttributes();
            String plugin = attributes.getValue(CoreApi.MANIFEST_PLUGIN);
            if (!"Minevanced".equals(plugin)) {
                throw new IOException("Not a Minevanced jar (plugin marker: " + plugin + ")");
            }

            String versionRaw = attributes.getValue(CoreApi.MANIFEST_VERSION);
            Version version;
            try {
                version = Version.parse(versionRaw);
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid Minevanced-Version in " + jar.getFileName() + ": " + versionRaw, exception);
            }

            String apiRaw = attributes.getValue(CoreApi.MANIFEST_CORE_API);
            int coreApi;
            try {
                coreApi = Integer.parseInt(apiRaw);
            } catch (NumberFormatException exception) {
                throw new IOException("Invalid Minevanced-Core-Api in " + jar.getFileName() + ": " + apiRaw, exception);
            }
            if (coreApi <= 0) {
                throw new IOException("Invalid Minevanced-Core-Api in " + jar.getFileName() + ": " + coreApi);
            }

            if (jarFile.getEntry("plugin.yml") == null) {
                throw new IOException("Missing plugin.yml in " + jar.getFileName());
            }
            String coreClassEntry = CoreApi.CORE_CLASS.replace('.', '/') + ".class";
            if (jarFile.getEntry(coreClassEntry) == null) {
                throw new IOException("Missing core class " + CoreApi.CORE_CLASS + " in " + jar.getFileName());
            }
            return new JarInfo(version, coreApi);
        }
    }
}
