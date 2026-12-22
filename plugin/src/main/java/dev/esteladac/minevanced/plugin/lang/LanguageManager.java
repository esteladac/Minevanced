package dev.esteladac.minevanced.plugin.lang;

import dev.esteladac.minevanced.plugin.config.Language;
import dev.esteladac.minevanced.plugin.util.YamlFiles;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/**
 * Loads bundled defaults from the active runtime jar and merges optional user
 * overrides from {@code plugins/Minevanced/lang/<code>.yml}.
 */
public final class LanguageManager {
    private static final String[] CODES = {"en", "fr"};

    private final Path langDirectory;
    private final Logger logger;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private volatile Snapshot snapshot = new Snapshot(Language.EN, new MessageCatalog(Map.of(), Map.of()));

    public LanguageManager(Path dataDirectory, Logger logger) {
        this.langDirectory = dataDirectory.resolve("lang");
        this.logger = logger;
    }

    public synchronized void reload(Language language, Path defaultsJar) {
        try {
            Files.createDirectories(langDirectory);
        } catch (IOException exception) {
            logger.warning("Could not create language directory: " + exception.getMessage());
        }

        Map<String, Map<String, String>> defaults = new LinkedHashMap<>();
        for (String code : CODES) {
            String entry = "messages/" + code + ".yml";
            String content = readDefault(entry, defaultsJar);
            if (content == null) {
                logger.warning("Bundled message file is missing: " + entry);
                defaults.put(code, Map.of());
            } else {
                defaults.put(code, parseFlattened(content, entry));
                Path userFile = langDirectory.resolve(code + ".yml");
                try {
                    if (!Files.isRegularFile(userFile)) {
                        Files.writeString(userFile, content, StandardCharsets.UTF_8);
                    }
                } catch (IOException exception) {
                    logger.warning("Could not write default language file " + userFile + ": " + exception.getMessage());
                }
            }
        }

        Map<String, String> english = merged(defaults.get("en"), readUserFile("en"));
        Map<String, String> french = merged(defaults.get("fr"), readUserFile("fr"));
        Map<String, String> active = language == Language.FR ? french : english;
        snapshot = new Snapshot(language, new MessageCatalog(active, english));
    }

    public Language language() {
        return snapshot.language();
    }

    public String languageCode() {
        return snapshot.language().code();
    }

    public Component message(String key) {
        return message(key, Map.of());
    }

    public Component message(String key, Map<String, String> placeholders) {
        Snapshot current = snapshot;
        Component prefix = render(current.catalog().resolve("prefix"), Map.of());
        Component body = render(current.catalog().resolve(key), placeholders, Map.of());
        return prefix.append(body);
    }

    public Component message(String key, Map<String, String> placeholders, Map<String, Component> componentPlaceholders) {
        Snapshot current = snapshot;
        Component prefix = render(current.catalog().resolve("prefix"), Map.of());
        Component body = render(current.catalog().resolve(key), placeholders, componentPlaceholders);
        return prefix.append(body);
    }

    public Component body(String key) {
        return body(key, Map.of());
    }

    public Component body(String key, Map<String, String> placeholders) {
        Snapshot current = snapshot;
        return render(current.catalog().resolve(key), placeholders);
    }

    public Component body(String key, Map<String, String> placeholders, Map<String, Component> componentPlaceholders) {
        Snapshot current = snapshot;
        return render(current.catalog().resolve(key), placeholders, componentPlaceholders);
    }

    public String plainMessage(String key, Map<String, String> placeholders) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(message(key, placeholders));
    }

    /**
     * Plain-text body of a message, without the prefix.
     */
    public String plain(String key) {
        Snapshot current = snapshot;
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(render(current.catalog().resolve(key), Map.of()));
    }

    private Component render(String raw, Map<String, String> placeholders) {
        return render(raw, placeholders, Map.of());
    }

    private Component render(String raw, Map<String, String> placeholders, Map<String, Component> componentPlaceholders) {
        TagResolver.Builder resolver = TagResolver.builder();
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            resolver.resolver(Placeholder.unparsed(entry.getKey(), entry.getValue()));
        }
        for (Map.Entry<String, Component> entry : componentPlaceholders.entrySet()) {
            resolver.resolver(Placeholder.component(entry.getKey(), entry.getValue()));
        }
        return miniMessage.deserialize(raw, resolver.build());
    }

    private Map<String, String> merged(Map<String, String> defaults, Map<String, String> overrides) {
        Map<String, String> merged = new LinkedHashMap<>(defaults == null ? Map.of() : defaults);
        merged.putAll(overrides);
        return merged;
    }

    private Map<String, String> readUserFile(String code) {
        Path file = langDirectory.resolve(code + ".yml");
        if (!Files.isRegularFile(file)) {
            return Map.of();
        }
        try {
            return YamlFiles.flatten(YamlFiles.load(file));
        } catch (Exception exception) {
            logger.warning("Could not read language file " + file + ": " + exception.getMessage());
            return Map.of();
        }
    }

    private Map<String, String> parseFlattened(String content, String source) {
        try {
            return YamlFiles.flatten(YamlFiles.parse(content));
        } catch (Exception exception) {
            logger.warning("Could not parse bundled message file " + source + ": " + exception.getMessage());
            return Map.of();
        }
    }

    private String readDefault(String entry, Path jarPath) {
        if (jarPath != null && Files.isRegularFile(jarPath)) {
            try (ZipFile zip = new ZipFile(jarPath.toFile())) {
                ZipEntry zipEntry = zip.getEntry(entry);
                if (zipEntry != null) {
                    try (InputStream input = zip.getInputStream(zipEntry)) {
                        return new String(input.readAllBytes(), StandardCharsets.UTF_8);
                    }
                }
            } catch (IOException exception) {
                logger.warning("Could not read " + entry + " from " + jarPath + ": " + exception.getMessage());
            }
        }

        try (InputStream input = LanguageManager.class.getClassLoader().getResourceAsStream(entry)) {
            if (input != null) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException exception) {
            logger.warning("Could not read bundled resource " + entry + ": " + exception.getMessage());
        }
        return null;
    }

    private record Snapshot(Language language, MessageCatalog catalog) {
    }
}
