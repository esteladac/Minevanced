package dev.esteladac.minevanced.plugin.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.esteladac.minevanced.plugin.util.YamlFiles;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BundledMessagesTest {
    @Test
    void englishAndFrenchBundlesHaveTheSameKeysIncludingGui() throws Exception {
        Map<String, String> english = load("messages/en.yml");
        Map<String, String> french = load("messages/fr.yml");
        assertEquals(english.keySet(), french.keySet());

        for (String key : new String[] {
                "gui.title.main", "gui.main.info.name", "gui.general.language.name",
                "gui.general.language.lore2", "gui.server.delay.name", "gui.updater.interval.name",
                "gui.web.note.lore1", "gui.actions.update-apply.name", "command.help.gui",
                "command.gui.players-only"
        }) {
            assertTrue(english.containsKey(key), "Missing English key " + key);
            assertTrue(french.containsKey(key), "Missing French key " + key);
        }
    }

    private static Map<String, String> load(String resource) throws Exception {
        try (InputStream input = BundledMessagesTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input, "Missing resource " + resource);
            return YamlFiles.flatten(YamlFiles.parse(new String(input.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }
}
