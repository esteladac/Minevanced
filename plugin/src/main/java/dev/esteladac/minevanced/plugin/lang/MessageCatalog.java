package dev.esteladac.minevanced.plugin.lang;

import java.util.Map;

/**
 * Resolves a message key from the active language with an English fallback.
 */
public final class MessageCatalog {
    private final Map<String, String> messages;
    private final Map<String, String> fallback;

    public MessageCatalog(Map<String, String> messages, Map<String, String> fallback) {
        this.messages = Map.copyOf(messages);
        this.fallback = Map.copyOf(fallback);
    }

    public String resolve(String key) {
        String value = messages.get(key);
        if (value == null) {
            value = fallback.get(key);
        }
        if (value == null) {
            value = "<red>Missing message: " + key + "</red>";
        }
        return value;
    }
}
