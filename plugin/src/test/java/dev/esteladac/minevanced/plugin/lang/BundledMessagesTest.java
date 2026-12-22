package dev.esteladac.minevanced.plugin.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.esteladac.minevanced.plugin.util.YamlFiles;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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
                "command.gui.players-only", "command.help.pack", "command.pack.players-only",
                "command.pack.disabled", "command.pack.sent", "command.pack.unavailable",
                "resourcepack.prompt"
        }) {
            assertTrue(english.containsKey(key), "Missing English key " + key);
            assertTrue(french.containsKey(key), "Missing French key " + key);
        }
    }

    @Test
    void guiAndPrefixMiniMessageTemplatesParseWithTheme() throws Exception {
        TagResolver.Builder resolver = TagResolver.builder();
        for (String placeholder : new String[] {
                "version", "core", "state", "language", "value", "delay", "autodl", "autoapply",
                "repo", "port", "address", "link", "session", "path", "url", "sessions", "pending",
                "error", "minutes"
        }) {
            resolver.resolver(Placeholder.unparsed(placeholder, "x"));
        }
        for (String resource : new String[] {"messages/en.yml", "messages/fr.yml"}) {
            Map<String, String> messages = load(resource);
            for (Map.Entry<String, String> entry : messages.entrySet()) {
                if (entry.getKey().equals("prefix") || entry.getKey().startsWith("gui.")
                        || entry.getKey().equals("resourcepack.prompt")) {
                    MiniMessage.miniMessage().deserialize(entry.getValue(), resolver.build());
                }
            }
        }
    }

    private static Map<String, String> load(String resource) throws Exception {
        try (InputStream input = BundledMessagesTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input, "Missing resource " + resource);
            return YamlFiles.flatten(YamlFiles.parse(new String(input.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }
}
