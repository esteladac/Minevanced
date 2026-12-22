package dev.esteladac.minevanced.plugin.util;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Small SnakeYAML helper used for configuration and message files.
 */
public final class YamlFiles {
    private YamlFiles() {
    }

    public static Map<String, Object> parse(String content) {
        if (content == null || content.isBlank()) {
            return Map.of();
        }
        Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
        Object loaded = yaml.load(content);
        return toStringMap(loaded);
    }

    public static Map<String, Object> load(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
            return toStringMap(yaml.load(reader));
        }
    }

    public static Object get(Map<String, Object> root, String dottedPath) {
        Object current = root;
        for (String part : dottedPath.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(part);
        }
        return current;
    }

    public static Map<String, String> flatten(Map<String, Object> root) {
        Map<String, String> result = new LinkedHashMap<>();
        flattenInto(root, "", result);
        return result;
    }

    private static void flattenInto(Map<?, ?> map, String prefix, Map<String, String> result) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            String key = prefix.isEmpty()
                    ? String.valueOf(entry.getKey())
                    : prefix + "." + entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                flattenInto(nested, key, result);
            } else if (value != null) {
                result.put(key, String.valueOf(value));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toStringMap(Object object) {
        if (!(object instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                value = toStringMap(nested);
            }
            result.put(String.valueOf(entry.getKey()), value);
        }
        return (Map<String, Object>) (Map<?, ?>) result;
    }
}
