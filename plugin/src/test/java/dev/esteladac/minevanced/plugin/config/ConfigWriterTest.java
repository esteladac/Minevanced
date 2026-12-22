package dev.esteladac.minevanced.plugin.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigWriterTest {
    private static final Logger LOGGER = Logger.getLogger("ConfigWriterTest");

    @TempDir
    Path tempDir;

    @Test
    void roundTripsAllSettingsThroughConfigFile() throws Exception {
        Settings original = new Settings(
                Language.FR,
                false,
                new PauseSettings(false, 5),
                new UpdaterSettings(false, "someone/Plugin", false, 3, 15, false, false, true),
                new WebSettings(true, "127.0.0.1", 9001, 7, 45, true, "/opt/cloudflared"),
                new ResourcePackSettings(true, false, true, "https://example.invalid/pack.zip",
                        "0123456789abcdef0123456789abcdef01234567"));
        Path config = tempDir.resolve("config.yml");

        ConfigWriter.write(config, original);
        String content = Files.readString(config);
        assertTrue(content.contains("# Language of player-facing messages"));
        assertTrue(content.contains("cloudflared-path: '/opt/cloudflared'"));

        Settings loaded = ConfigLoader.load(config, LOGGER);
        assertEquals(original, loaded);
    }

    @Test
    void usesWebDefaultsWhenMissingAndParsesCustomWebSettings() throws Exception {
        Settings defaults = ConfigLoader.load(tempDir.resolve("absent.yml"), LOGGER);
        assertEquals(WebSettings.defaults(), defaults.web());
        assertTrue(defaults.web().enabled());
        assertEquals(PauseSettings.defaults(), defaults.pauseWhenEmpty());
        assertTrue(defaults.pauseWhenEmpty().enabled());
        assertEquals(1, defaults.pauseWhenEmpty().delaySeconds());
        assertEquals(ResourcePackSettings.defaults(), defaults.resourcePack());
        assertTrue(defaults.resourcePack().enabled());
        assertTrue(defaults.resourcePack().offerOnJoin());
        assertFalse(defaults.resourcePack().force());

        Path config = tempDir.resolve("web.yml");
        Files.writeString(config, """
                web:
                  enabled: false
                  bind-address: 127.0.0.1
                  port: 9999
                  link-ttl-minutes: 2
                  session-ttl-minutes: 10
                  tunnel:
                    auto-download: false
                    cloudflared-path: /usr/local/bin/cloudflared
                """);
        Settings loaded = ConfigLoader.load(config, LOGGER);
        assertFalse(loaded.web().enabled());
        assertFalse(loaded.web().autoDownloadCloudflared());
        assertEquals(9999, loaded.web().port());
        assertEquals(2, loaded.web().linkTtlMinutes());
        assertEquals(10, loaded.web().sessionTtlMinutes());
        assertEquals("/usr/local/bin/cloudflared", loaded.web().cloudflaredPath());
    }

    @Test
    void fallsBackOnInvalidWebValues() throws Exception {
        Path config = tempDir.resolve("invalid-web.yml");
        Files.writeString(config, """
                web:
                  bind-address: "bad address"
                  port: 70000
                  link-ttl-minutes: 0
                  session-ttl-minutes: 999999
                  tunnel:
                    cloudflared-path: ""
                """);
        Settings loaded = ConfigLoader.load(config, LOGGER);
        assertEquals("127.0.0.1", loaded.web().bindAddress());
        assertEquals(8765, loaded.web().port());
        assertEquals(1, loaded.web().linkTtlMinutes());
        assertEquals(10080, loaded.web().sessionTtlMinutes());
        assertTrue(loaded.web().autoDownloadCloudflared());
        assertEquals("cloudflared", loaded.web().cloudflaredPath());
        assertEquals(PauseSettings.defaults(), loaded.pauseWhenEmpty());
        assertEquals(ResourcePackSettings.defaults(), loaded.resourcePack());
    }
}
