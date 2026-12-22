package dev.esteladac.minevanced.plugin.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.esteladac.minevanced.plugin.config.UpdaterSettings;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Talks to the GitHub Releases API and downloads verified release assets.
 */
public final class GitHubReleaseSource {
    private static final long MAX_DOWNLOAD_BYTES = 100L * 1024 * 1024;
    private static final String USER_AGENT = "Minevanced-Plugin";

    private final Path cacheDirectory;
    private final Logger logger;
    private final HttpClient client;

    public GitHubReleaseSource(Path cacheDirectory, Logger logger) {
        this.cacheDirectory = cacheDirectory;
        this.logger = logger;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        try {
            Files.createDirectories(cacheDirectory);
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Could not create updater cache directory: " + exception.getMessage(), exception);
        }
    }

    public ReleaseInfo fetchLatest(UpdaterSettings settings) throws UpdateException {
        String repository = settings.repository();
        String endpoint = settings.includePrereleases()
                ? "https://api.github.com/repos/" + repository + "/releases?per_page=20"
                : "https://api.github.com/repos/" + repository + "/releases/latest";
        String cacheKey = repository.replace('/', '_') + (settings.includePrereleases() ? "_pre" : "_latest");
        Path bodyCache = cacheDirectory.resolve("release-" + cacheKey + ".json");
        Path etagCache = cacheDirectory.resolve("release-" + cacheKey + ".etag");

        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", USER_AGENT)
                    .GET();
            String token = System.getenv("GITHUB_TOKEN");
            if (token != null && !token.isBlank()) {
                builder.header("Authorization", "Bearer " + token.trim());
            }
            if (Files.isRegularFile(bodyCache) && Files.isRegularFile(etagCache)) {
                String etag = Files.readString(etagCache, StandardCharsets.UTF_8);
                if (!etag.isBlank()) {
                    builder.header("If-None-Match", etag.trim());
                }
            }

            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String body;
            if (status == 304) {
                if (!Files.isRegularFile(bodyCache)) {
                    throw new UpdateException("GitHub returned 304 but no cached release is available.");
                }
                body = Files.readString(bodyCache, StandardCharsets.UTF_8);
            } else if (status == 200) {
                body = response.body();
                writeStringAtomically(bodyCache, body);
                Optional<String> etag = response.headers().firstValue("ETag");
                if (etag.isPresent()) {
                    writeStringAtomically(etagCache, etag.get());
                }
            } else {
                throw new UpdateException(describeHttpError(status, response.body()));
            }
            return parseRelease(body, settings.includePrereleases());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new UpdateException("Update check was interrupted.", exception);
        } catch (IOException exception) {
            throw new UpdateException("Could not reach GitHub: " + exception.getMessage(), exception);
        }
    }

    public void download(ReleaseInfo release, Path target) throws UpdateException {
        String expectedSha256 = resolveExpectedChecksum(release);
        Path parent = target.toAbsolutePath().getParent();
        Path temporary = null;
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            temporary = Files.createTempFile(parent, ".Minevanced-download-", ".part");

            HttpRequest request = HttpRequest.newBuilder(URI.create(release.assetUrl()))
                    .timeout(Duration.ofMinutes(2))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(request,
                    HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                try (InputStream ignored = response.body()) {
                    // Drain/close the error body before reporting the status.
                }
                throw new UpdateException("GitHub returned HTTP " + response.statusCode()
                        + " while downloading the update.");
            }

            MessageDigest digest = Checksums.newDigest();
            long total = 0;
            byte[] buffer = new byte[64 * 1024];
            try (InputStream input = response.body();
                 OutputStream output = Files.newOutputStream(temporary)) {
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_DOWNLOAD_BYTES) {
                        throw new UpdateException("Update asset exceeds the maximum allowed size.");
                    }
                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                }
            }

            String actualSha256 = HexFormat.of().formatHex(digest.digest());
            if (!actualSha256.equalsIgnoreCase(expectedSha256)) {
                throw new UpdateException("SHA-256 mismatch for " + release.jarName()
                        + " (expected " + expectedSha256 + ", got " + actualSha256 + ").");
            }

            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new UpdateException("Update download was interrupted.", exception);
        } catch (IOException exception) {
            throw new UpdateException("Could not download update: " + exception.getMessage(), exception);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private String resolveExpectedChecksum(ReleaseInfo release) throws UpdateException {
        String expected = null;
        if (release.checksumUrl() != null && !release.checksumUrl().isBlank()) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(release.checksumUrl()))
                        .timeout(Duration.ofSeconds(30))
                        .header("User-Agent", USER_AGENT)
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() != 200) {
                    throw new UpdateException("GitHub returned HTTP " + response.statusCode()
                            + " while fetching the checksum.");
                }
                expected = Checksums.parseSha256Text(response.body());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new UpdateException("Checksum request was interrupted.", exception);
            } catch (IOException exception) {
                throw new UpdateException("Could not download checksum: " + exception.getMessage(), exception);
            } catch (IllegalArgumentException exception) {
                throw new UpdateException("Invalid checksum asset: " + exception.getMessage(), exception);
            }
        }
        if (release.digest() != null && !release.digest().isBlank()) {
            try {
                String digest = Checksums.normalizeDigestHeader(release.digest());
                if (expected != null && !expected.equals(digest)) {
                    throw new UpdateException("Checksum asset and GitHub asset digest do not match.");
                }
                expected = digest;
            } catch (IllegalArgumentException exception) {
                throw new UpdateException("Invalid GitHub asset digest: " + exception.getMessage(), exception);
            }
        }
        if (expected == null) {
            throw new UpdateException("No SHA-256 checksum is available for " + release.jarName()
                    + "; refusing to install it.");
        }
        return expected;
    }

    /**
     * Parses either a single release object or an array of releases. Exposed for tests.
     */
    public static ReleaseInfo parseRelease(String body, boolean includePrereleases) throws UpdateException {
        JsonElement root;
        try {
            root = JsonParser.parseString(body);
        } catch (RuntimeException exception) {
            throw new UpdateException("GitHub returned an invalid JSON response.", exception);
        }

        if (root.isJsonArray()) {
            UpdateException lastFailure = null;
            for (JsonElement element : (JsonArray) root) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject release = element.getAsJsonObject();
                if (isTruthy(release, "draft")) {
                    continue;
                }
                if (!includePrereleases && isTruthy(release, "prerelease")) {
                    continue;
                }
                try {
                    return parseSingle(release);
                } catch (UpdateException exception) {
                    lastFailure = exception;
                }
            }
            throw lastFailure != null ? lastFailure : new UpdateException("No suitable GitHub release was found.");
        }

        if (root.isJsonObject()) {
            JsonObject release = root.getAsJsonObject();
            if (isTruthy(release, "draft")) {
                throw new UpdateException("The latest GitHub release is a draft.");
            }
            if (!includePrereleases && isTruthy(release, "prerelease")) {
                throw new UpdateException("The latest GitHub release is a pre-release; enable include-prereleases to use it.");
            }
            return parseSingle(release);
        }
        throw new UpdateException("GitHub returned an unexpected release payload.");
    }

    private static ReleaseInfo parseSingle(JsonObject release) throws UpdateException {
        String tag = stringMember(release, "tag_name");
        if (tag == null) {
            throw new UpdateException("Release has no tag_name.");
        }
        Version version;
        try {
            version = Version.parse(tag);
        } catch (IllegalArgumentException exception) {
            throw new UpdateException("Release tag '" + tag + "' is not a semantic version.", exception);
        }

        String expectedJar = "Minevanced-" + version + ".jar";
        JsonElement assetsElement = release.get("assets");
        if (assetsElement == null || !assetsElement.isJsonArray()) {
            throw new UpdateException("Release " + tag + " has no assets.");
        }

        String assetUrl = null;
        String checksumUrl = null;
        String digest = null;
        long size = 0;
        for (JsonElement element : (JsonArray) assetsElement) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject asset = element.getAsJsonObject();
            String name = stringMember(asset, "name");
            if (name == null) {
                continue;
            }
            if (name.equals(expectedJar)) {
                assetUrl = stringMember(asset, "browser_download_url");
                digest = stringMember(asset, "digest");
                JsonElement sizeElement = asset.get("size");
                if (sizeElement != null && sizeElement.isJsonPrimitive()) {
                    try {
                        size = sizeElement.getAsLong();
                    } catch (RuntimeException ignored) {
                    }
                }
            } else if (name.equals(expectedJar + ".sha256") || name.equals(expectedJar + ".sha256.txt")) {
                checksumUrl = stringMember(asset, "browser_download_url");
            }
        }

        if (assetUrl == null) {
            throw new UpdateException("Release " + tag + " has no " + expectedJar + " asset.");
        }
        if (size > MAX_DOWNLOAD_BYTES) {
            throw new UpdateException("Release asset " + expectedJar + " is too large.");
        }
        if (checksumUrl == null && (digest == null || digest.isBlank())) {
            throw new UpdateException("Release " + tag + " has no SHA-256 checksum asset or digest; refusing to update.");
        }
        return new ReleaseInfo(version, tag, expectedJar, assetUrl, checksumUrl, digest, size);
    }

    private static boolean isTruthy(JsonObject object, String member) {
        JsonElement element = object.get(member);
        return element != null && element.isJsonPrimitive() && element.getAsBoolean();
    }

    private static String stringMember(JsonObject object, String member) {
        JsonElement element = object.get(member);
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        String value = element.getAsString();
        return value.isBlank() ? null : value;
    }

    private static String describeHttpError(int status, String body) {
        if (status == 404) {
            return "Repository or release not found on GitHub (HTTP 404).";
        }
        if (status == 403 || status == 429) {
            String lower = body == null ? "" : body.toLowerCase();
            if (lower.contains("rate limit")) {
                return "GitHub API rate limit reached (HTTP " + status + "). Try again later.";
            }
            return "GitHub denied the request (HTTP " + status + ").";
        }
        return "GitHub API returned HTTP " + status + ".";
    }

    private static void writeStringAtomically(Path target, String content) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = Files.createTempFile(parent, ".Minevanced-cache-", ".tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
        } finally {
            if (temporary != null) {
                Files.deleteIfExists(temporary);
            }
        }
    }
}
