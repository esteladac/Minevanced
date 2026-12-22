package dev.esteladac.minevanced.plugin.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.esteladac.minevanced.plugin.config.Language;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Logger;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LanguageManagerTest {
    private static final Logger LOGGER = Logger.getLogger("LanguageManagerTest");

    @TempDir
    Path tempDir;

    @Test
    void loadsBundledDefaultsAndAllowsUserOverrides() throws Exception {
        Path jar = createDefaultsJar();
        Path dataDir = tempDir.resolve("data");
        LanguageManager manager = new LanguageManager(dataDir, LOGGER);

        manager.reload(Language.EN, jar);
        assertEquals(Language.EN, manager.language());
        assertEquals("Hello there", manager.plain("greeting"));
        assertTrue(Files.isRegularFile(dataDir.resolve("lang/en.yml")));
        assertTrue(Files.isRegularFile(dataDir.resolve("lang/fr.yml")));

        manager.reload(Language.FR, jar);
        assertEquals(Language.FR, manager.language());
        assertEquals("Bonjour", manager.plain("greeting"));

        // English fallback for a key omitted from the French bundle.
        Files.writeString(dataDir.resolve("lang/fr.yml"), "greeting: 'Salut'\n");
        manager.reload(Language.FR, jar);
        assertEquals("Salut", manager.plain("greeting"));
        assertEquals("Only English", manager.plain("english-only"));

        String rendered = PlainTextComponentSerializer.plainText()
                .serialize(manager.message("greeting", Map.of("name", "Esteban")));
        assertTrue(rendered.contains("Salut"), rendered);
        String withPlaceholder = PlainTextComponentSerializer.plainText()
                .serialize(manager.message("welcome", Map.of("name", "Esteban")));
        assertEquals("Bienvenue Esteban", withPlaceholder);
    }

    private Path createDefaultsJar() throws Exception {
        Path jar = tempDir.resolve("defaults.jar");
        try (OutputStream output = Files.newOutputStream(jar);
             JarOutputStream jarOutput = new JarOutputStream(output)) {
            writeEntry(jarOutput, "messages/en.yml", """
                    prefix: ''
                    greeting: 'Hello there'
                    welcome: 'Welcome <name>'
                    english-only: 'Only English'
                    """);
            writeEntry(jarOutput, "messages/fr.yml", """
                    prefix: ''
                    greeting: 'Bonjour'
                    welcome: 'Bienvenue <name>'
                    """);
        }
        return jar;
    }

    private static void writeEntry(JarOutputStream output, String name, String content) throws Exception {
        output.putNextEntry(new JarEntry(name));
        output.write(content.getBytes(StandardCharsets.UTF_8));
        output.closeEntry();
    }
}
