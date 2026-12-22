package dev.esteladac.minevanced.plugin.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MessageCatalogTest {
    @Test
    void usesActiveLanguageThenEnglishFallback() {
        MessageCatalog catalog = new MessageCatalog(
                Map.of("hello", "Bonjour", "only-fr", "Seulement français"),
                Map.of("hello", "Hello", "missing-fr", "English fallback"));
        assertEquals("Bonjour", catalog.resolve("hello"));
        assertEquals("Seulement français", catalog.resolve("only-fr"));
        assertEquals("English fallback", catalog.resolve("missing-fr"));
    }
}
