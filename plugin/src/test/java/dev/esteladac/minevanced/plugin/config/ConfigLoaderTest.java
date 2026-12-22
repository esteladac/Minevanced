package dev.esteladac.minevanced.plugin.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {
    private static final Logger LOGGER = Logger.getLogger("ConfigLoaderTest");

    @TempDir
    Path tempDir;

    @Test
    void usesEnglishAndSafeDefaultsWhenConfigMissing() {
        Settings settings = ConfigLoader.load(tempDir.resolve("missing.yml"), LOGGER);
        assertEquals(Language.EN, settings.language());
        assertTrue(settings.notifyAdminsOnJoin());
        assertTrue(settings.updater().enabled());
        assertEquals("esteladac/Minevanced", settings.updater().repository());
        assertEquals(360, settings.updater().checkIntervalMinutes());
    }

    @Test
    void loadsFrenchAndUpdaterSettings() throws Exception {
        Path config = tempDir.resolve("config.yml");
        Files.writeString(config, """
                language: fr
                notify-admins-on-join: false
                updater:
                  enabled: false
                  repository: someone/Plugin
                  check-on-startup: false
                  initial-delay-seconds: 3
                  check-interval-minutes: 15
                  auto-download: false
                  auto-apply: false
                  include-prereleases: true
                """);
        Settings settings = ConfigLoader.load(config, LOGGER);
        assertEquals(Language.FR, settings.language());
        assertFalse(settings.notifyAdminsOnJoin());
        assertFalse(settings.updater().enabled());
        assertEquals("someone/Plugin", settings.updater().repository());
        assertFalse(settings.updater().checkOnStartup());
        assertEquals(3, settings.updater().initialDelaySeconds());
        assertEquals(15, settings.updater().checkIntervalMinutes());
        assertFalse(settings.updater().autoDownload());
        assertFalse(settings.updater().autoApply());
        assertTrue(settings.updater().includePrereleases());
    }

    @Test
    void fallsBackToEnglishAndDefaultRepositoryOnInvalidValues() throws Exception {
        Path config = tempDir.resolve("config.yml");
        Files.writeString(config, """
                language: de
                updater:
                  repository: not-a-repo
                  check-interval-minutes: 0
                  initial-delay-seconds: -5
                """);
        Settings settings = ConfigLoader.load(config, LOGGER);
        assertEquals(Language.EN, settings.language());
        assertEquals("esteladac/Minevanced", settings.updater().repository());
        assertEquals(1, settings.updater().checkIntervalMinutes());
        assertEquals(0, settings.updater().initialDelaySeconds());
        assertEquals(WebSettings.defaults(), settings.web());
    }
}
