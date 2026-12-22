package dev.esteladac.minevanced.plugin.resourcepack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ResourcePackAssetsTest {
    @Test
    void bundledHashResourceIsAValidSha1() throws Exception {
        try (InputStream input = ResourcePackAssetsTest.class.getClassLoader().getResourceAsStream("resourcepack.sha1")) {
            assertNotNull(input, "Missing generated resourcepack.sha1 in plugin resources");
            String hash = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
            assertTrue(hash.matches("[0-9a-f]{40}"), "Invalid SHA-1: " + hash);
        }
    }

    @Test
    void resourcePackMetadataAndModelsReferenceExistingTextures() throws Exception {
        Path root = locateResourcePackRoot();
        Path resources = root.resolve("src/main/resources");
        assertTrue(Files.isRegularFile(resources.resolve("pack.png")));
        assertTrue(Files.isRegularFile(resources.resolve(
                "assets/minecraft/textures/gui/container/generic_54.png")));

        JsonObject meta = json(resources.resolve("pack.mcmeta")).getAsJsonObject("pack");
        assertTrue(meta.has("min_format"));
        assertTrue(meta.has("max_format"));
        assertEquals(97, meta.getAsJsonArray("min_format").get(0).getAsInt());
        assertEquals(97, meta.getAsJsonArray("max_format").get(0).getAsInt());

        List<Path> itemDefinitions;
        try (Stream<Path> stream = Files.list(resources.resolve("assets/minevanced/items"))) {
            itemDefinitions = stream.filter(path -> path.getFileName().toString().startsWith("gui_"))
                    .filter(path -> path.toString().endsWith(".json")).toList();
        }
        assertTrue(itemDefinitions.size() >= 20, "Expected custom GUI item models");

        for (Path itemDefinition : itemDefinitions) {
            String fileName = itemDefinition.getFileName().toString();
            String key = fileName.substring(0, fileName.length() - ".json".length());
            JsonObject model = json(itemDefinition).getAsJsonObject("model");
            assertEquals("minecraft:model", model.get("type").getAsString());
            String modelId = model.get("model").getAsString();
            assertTrue(modelId.startsWith("minevanced:gui/"), "Unexpected model id " + modelId);
            String icon = modelId.substring("minevanced:gui/".length());

            Path modelFile = resources.resolve("assets/minevanced/models/gui/" + icon + ".json");
            assertTrue(Files.isRegularFile(modelFile), "Missing model file for " + key);
            JsonObject modelJson = json(modelFile);
            assertEquals("minecraft:item/generated", modelJson.get("parent").getAsString());
            String texture = modelJson.getAsJsonObject("textures").get("layer0").getAsString();
            assertEquals("minevanced:gui/" + icon, texture);
            assertTrue(Files.isRegularFile(resources.resolve(
                            "assets/minevanced/textures/gui/" + icon + ".png")),
                    "Missing icon texture for " + icon);
            assertTrue(Files.isRegularFile(root.resolve("art/svg/" + icon + ".svg")),
                    "Missing SVG source for " + icon);
        }
    }

    private static Path locateResourcePackRoot() {
        Path fromModule = Path.of("..", "resourcepack").normalize();
        if (Files.isDirectory(fromModule)) {
            return fromModule;
        }
        Path fromRoot = Path.of("resourcepack");
        if (Files.isDirectory(fromRoot)) {
            return fromRoot;
        }
        throw new AssertionError("Could not locate resourcepack directory");
    }

    private static JsonObject json(Path file) throws Exception {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
