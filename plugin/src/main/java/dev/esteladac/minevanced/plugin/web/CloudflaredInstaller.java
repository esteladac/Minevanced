package dev.esteladac.minevanced.plugin.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.esteladac.minevanced.plugin.update.Checksums;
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
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Resolves the cloudflared executable and, when no usable binary is found,
 * downloads the official Cloudflare release into {@code plugins/Minevanced/tunnel/}.
 */
public final class CloudflaredInstaller {
    private static final String RELEASE_API = "https://api.github.com/repos/cloudflare/cloudflared/releases/latest";
    private static final String USER_AGENT = "Minevanced-Plugin";
    private static final long MAX_DOWNLOAD_BYTES = 150L * 1024 * 1024;

    private final Path tunnelDirectory;
    private final Logger logger;
    private final HttpClient client;
    private final String osName;
    private final String osArch;

    public CloudflaredInstaller(Path dataDirectory, Logger logger) {
        this(dataDirectory, logger, System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
    }

    CloudflaredInstaller(Path dataDirectory, Logger logger, String osName, String osArch) {
        this.tunnelDirectory = dataDirectory.resolve("tunnel");
        this.logger = logger;
        this.osName = osName == null ? "" : osName;
        this.osArch = osArch == null ? "" : osArch;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * Returns a usable cloudflared path: the configured executable if found,
     * otherwise the managed binary in the plugin data folder (downloaded if
     * auto-download is enabled).
     */
    public synchronized Path resolveExecutable(String configuredPath, boolean autoDownload) throws WebException {
        String configured = configuredPath == null ? "" : configuredPath.trim();
        boolean forceManaged = configured.isEmpty() || configured.equalsIgnoreCase("auto");
        if (!forceManaged) {
            Path found = locateConfigured(configured);
            if (found != null) {
                ensureExecutable(found);
                return found;
            }
        }

        Path managed = managedBinaryPath();
        if (Files.isRegularFile(managed) && fileSize(managed) > 0) {
            ensureExecutable(managed);
            return managed;
        }

        if (!autoDownload) {
            throw new WebException(502, "cloudflared was not found ('" + configured
                    + "') and web.tunnel.auto-download is disabled. Install cloudflared or enable auto-download.");
        }

        downloadManaged(managed);
        return managed;
    }

    public Path managedBinaryPath() {
        return tunnelDirectory.resolve(isWindows() ? "cloudflared.exe" : "cloudflared");
    }

    private Path locateConfigured(String configured) {
        Path direct;
        try {
            direct = Path.of(configured);
        } catch (InvalidPathException exception) {
            return null;
        }
        if (direct.isAbsolute() || configured.contains("/") || configured.contains("\\")) {
            return Files.isRegularFile(direct) ? direct.toAbsolutePath() : null;
        }
        return findOnPath(configured);
    }

    private Path findOnPath(String executable) {
        String pathEnvironment = System.getenv("PATH");
        if (pathEnvironment == null || pathEnvironment.isBlank()) {
            return null;
        }
        for (String entry : pathEnvironment.split(Pattern.quote(java.io.File.pathSeparator))) {
            if (entry.isBlank()) {
                continue;
            }
            String rawDirectory = entry.trim();
            if (rawDirectory.length() >= 2 && rawDirectory.startsWith("\"") && rawDirectory.endsWith("\"")) {
                rawDirectory = rawDirectory.substring(1, rawDirectory.length() - 1);
            }
            Path directory;
            try {
                directory = Path.of(rawDirectory);
            } catch (InvalidPathException exception) {
                continue;
            }
            List<String> names = isWindows()
                    ? List.of(executable, executable + ".exe", executable + ".cmd", executable + ".bat")
                    : List.of(executable);
            for (String name : names) {
                Path candidate = directory.resolve(name);
                if (Files.isRegularFile(candidate)) {
                    return candidate.toAbsolutePath();
                }
            }
        }
        return null;
    }

    private void downloadManaged(Path target) throws WebException {
        try {
            Files.createDirectories(tunnelDirectory);
        } catch (IOException exception) {
            throw new WebException(500, "Could not create tunnel directory " + tunnelDirectory + ": "
                    + exception.getMessage(), exception);
        }

        ReleaseAsset asset = fetchLatestAsset();
        Path downloaded = null;
        Path extracted = null;
        try {
            downloaded = Files.createTempFile(tunnelDirectory, ".cloudflared-download-", ".part");
            logger.info("Downloading cloudflared " + asset.tag() + " (" + asset.assetName() + ") to " + target + "...");
            downloadTo(asset, downloaded);
            verifySha256(downloaded, asset.sha256());

            Path binarySource = downloaded;
            if (asset.assetName().endsWith(".tgz")) {
                extracted = Files.createTempFile(tunnelDirectory, ".cloudflared-extract-", ".part");
                extractCloudflaredFromTarGz(downloaded, extracted);
                binarySource = extracted;
            }

            ensureExecutable(binarySource);
            moveAtomically(binarySource, target);
            writeVersionMetadata(asset);
            logger.info("Installed cloudflared " + asset.tag() + " at " + target + ".");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new WebException(503, "cloudflared download was interrupted.", exception);
        } catch (IOException exception) {
            throw new WebException(502, "Could not download cloudflared: " + exception.getMessage(), exception);
        } finally {
            deleteQuietly(downloaded);
            deleteQuietly(extracted);
        }
    }

    private ReleaseAsset fetchLatestAsset() throws WebException {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(RELEASE_API))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", USER_AGENT)
                    .GET();
            String token = System.getenv("GITHUB_TOKEN");
            if (token != null && !token.isBlank()) {
                builder.header("Authorization", "Bearer " + token.trim());
            }
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new WebException(502, "GitHub API returned HTTP " + response.statusCode()
                        + " while looking up cloudflared releases.");
            }
            return parseRelease(response.body(), osName, osArch);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new WebException(503, "cloudflared release lookup was interrupted.", exception);
        } catch (IOException exception) {
            throw new WebException(502, "Could not reach GitHub to download cloudflared: "
                    + exception.getMessage(), exception);
        }
    }

    private void downloadTo(ReleaseAsset asset, Path target) throws IOException, InterruptedException, WebException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(asset.downloadUrl()))
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            try (InputStream ignored = response.body()) {
                // Close the error body.
            }
            throw new WebException(502, "GitHub returned HTTP " + response.statusCode()
                    + " while downloading cloudflared.");
        }

        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        try (InputStream input = response.body();
             OutputStream output = Files.newOutputStream(target,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_DOWNLOAD_BYTES) {
                    throw new IOException("cloudflared download exceeds the maximum allowed size.");
                }
                output.write(buffer, 0, read);
            }
        }
        if (total == 0) {
            throw new IOException("Downloaded cloudflared binary is empty.");
        }
    }

    private void verifySha256(Path file, String expectedSha256) throws IOException, WebException {
        String actual = Checksums.sha256Hex(file);
        if (!actual.equalsIgnoreCase(expectedSha256)) {
            throw new WebException(502, "SHA-256 mismatch for cloudflared download (expected "
                    + expectedSha256 + ", got " + actual + ").");
        }
    }

    private void ensureExecutable(Path file) throws WebException {
        if (isWindows()) {
            return;
        }
        if (file.toFile().canExecute()) {
            return;
        }
        boolean changed;
        try {
            changed = file.toFile().setExecutable(true, true);
        } catch (SecurityException exception) {
            changed = false;
        }
        if (!changed && !file.toFile().canExecute()) {
            throw new WebException(500, "Could not mark cloudflared as executable: " + file);
        }
    }

    private void writeVersionMetadata(ReleaseAsset asset) {
        Path metadata = tunnelDirectory.resolve("cloudflared.version");
        String content = asset.tag() + " " + asset.assetName() + " sha256:" + asset.sha256() + System.lineSeparator();
        try {
            Path temporary = Files.createTempFile(tunnelDirectory, ".cloudflared-version-", ".tmp");
            try {
                Files.writeString(temporary, content, StandardCharsets.UTF_8);
                moveAtomically(temporary, metadata);
            } finally {
                deleteQuietly(temporary);
            }
        } catch (IOException exception) {
            logger.log(Level.FINE, "Could not write cloudflared version metadata", exception);
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static long fileSize(Path file) {
        try {
            return Files.size(file);
        } catch (IOException exception) {
            return -1;
        }
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
        }
    }

    private boolean isWindows() {
        String lower = osName.toLowerCase(Locale.ROOT);
        return lower.contains("win");
    }

    /**
     * Maps the running OS/architecture to the official cloudflared release asset.
     */
    static Optional<String> assetNameFor(String osName, String osArch) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        String arch = osArch == null ? "" : osArch.toLowerCase(Locale.ROOT);
        boolean amd64 = arch.equals("amd64") || arch.equals("x86_64") || arch.equals("x64");
        boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
        boolean x86 = arch.equals("x86") || arch.equals("i386") || arch.equals("i486")
                || arch.equals("i586") || arch.equals("i686");
        boolean arm = arch.equals("arm") || arch.startsWith("armv");

        if (os.contains("linux")) {
            if (amd64) {
                return Optional.of("cloudflared-linux-amd64");
            }
            if (arm64) {
                return Optional.of("cloudflared-linux-arm64");
            }
            if (arm) {
                return Optional.of("cloudflared-linux-arm");
            }
            if (x86) {
                return Optional.of("cloudflared-linux-386");
            }
        } else if (os.contains("win")) {
            if (amd64) {
                return Optional.of("cloudflared-windows-amd64.exe");
            }
            if (x86) {
                return Optional.of("cloudflared-windows-386.exe");
            }
        } else if (os.contains("mac") || os.contains("darwin") || os.contains("osx")) {
            if (amd64) {
                return Optional.of("cloudflared-darwin-amd64.tgz");
            }
            if (arm64) {
                return Optional.of("cloudflared-darwin-arm64.tgz");
            }
        }
        return Optional.empty();
    }

    static ReleaseAsset parseRelease(String json, String osName, String osArch) throws WebException {
        Optional<String> expectedAsset = assetNameFor(osName, osArch);
        if (expectedAsset.isEmpty()) {
            throw new WebException(502, "No official cloudflared build is available for "
                    + osName + "/" + osArch + ". Install cloudflared manually and set web.tunnel.cloudflared-path.");
        }
        String assetName = expectedAsset.get();

        JsonObject release;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) {
                throw new WebException(502, "GitHub returned an unexpected cloudflared release payload.");
            }
            release = root.getAsJsonObject();
        } catch (RuntimeException exception) {
            throw new WebException(502, "GitHub returned invalid JSON for the cloudflared release.", exception);
        }

        String tag = stringMember(release, "tag_name");
        if (tag == null) {
            throw new WebException(502, "cloudflared release has no tag_name.");
        }
        JsonElement assetsElement = release.get("assets");
        if (assetsElement == null || !assetsElement.isJsonArray()) {
            throw new WebException(502, "cloudflared release has no assets.");
        }

        JsonArray assets = assetsElement.getAsJsonArray();
        for (JsonElement element : assets) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject asset = element.getAsJsonObject();
            String name = stringMember(asset, "name");
            if (!assetName.equals(name)) {
                continue;
            }
            String url = stringMember(asset, "browser_download_url");
            if (url == null) {
                throw new WebException(502, "cloudflared asset " + assetName + " has no download URL.");
            }
            long size = 0;
            JsonElement sizeElement = asset.get("size");
            if (sizeElement != null && sizeElement.isJsonPrimitive()) {
                try {
                    size = sizeElement.getAsLong();
                } catch (RuntimeException ignored) {
                }
            }
            if (size > MAX_DOWNLOAD_BYTES) {
                throw new WebException(502, "cloudflared asset " + assetName + " is too large.");
            }
            String digest = stringMember(asset, "digest");
            if (digest == null) {
                throw new WebException(502, "cloudflared asset " + assetName
                        + " has no SHA-256 digest; refusing to download it.");
            }
            String sha256;
            try {
                sha256 = Checksums.normalizeDigestHeader(digest);
            } catch (IllegalArgumentException exception) {
                throw new WebException(502, "Invalid cloudflared asset digest: " + digest, exception);
            }
            return new ReleaseAsset(tag, assetName, url, sha256, size);
        }
        throw new WebException(502, "cloudflared release " + tag + " has no " + assetName + " asset.");
    }

    private static String stringMember(JsonObject object, String member) {
        JsonElement element = object.get(member);
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        String value = element.getAsString();
        return value.isBlank() ? null : value;
    }

    /**
     * Minimal tar.gz extractor for the single {@code cloudflared} binary shipped
     * in the macOS release archive.
     */
    static void extractCloudflaredFromTarGz(Path archive, Path target) throws IOException {
        byte[] header = new byte[512];
        try (InputStream fileInput = Files.newInputStream(archive);
             GZIPInputStream gzip = new GZIPInputStream(fileInput);
             OutputStream output = Files.newOutputStream(target,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            boolean found = false;
            while (readFullyBlock(gzip, header)) {
                if (isZeroBlock(header)) {
                    break;
                }
                String name = readTarString(header, 0, 100);
                String prefix = readTarString(header, 345, 155);
                if (!prefix.isEmpty()) {
                    name = prefix + "/" + name;
                }
                long size = parseTarSize(header);
                byte type = header[156];
                boolean regularFile = type == 0 || type == '0';
                String baseName = name;
                int slash = baseName.lastIndexOf('/');
                if (slash >= 0) {
                    baseName = baseName.substring(slash + 1);
                }
                if (regularFile && (baseName.equals("cloudflared") || baseName.equals("cloudflared.exe"))) {
                    copyExactly(gzip, output, size);
                    output.flush();
                    found = true;
                    break;
                }
                skipExactly(gzip, size + paddingFor(size));
            }
            if (!found) {
                throw new IOException("cloudflared binary was not found in the downloaded archive.");
            }
        }
    }

    private static boolean readFullyBlock(InputStream input, byte[] buffer) throws IOException {
        int offset = 0;
        while (offset < buffer.length) {
            int read = input.read(buffer, offset, buffer.length - offset);
            if (read == -1) {
                if (offset == 0) {
                    return false;
                }
                throw new IOException("Truncated tar archive.");
            }
            offset += read;
        }
        return true;
    }

    private static boolean isZeroBlock(byte[] block) {
        for (byte value : block) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    private static String readTarString(byte[] header, int offset, int length) {
        int end = offset;
        int maximum = offset + length;
        while (end < maximum && header[end] != 0) {
            end++;
        }
        return new String(header, offset, end - offset, StandardCharsets.UTF_8);
    }

    private static long parseTarSize(byte[] header) throws IOException {
        String raw = new String(header, 124, 12, StandardCharsets.US_ASCII).trim();
        if (raw.isEmpty()) {
            return 0;
        }
        try {
            return Long.parseLong(raw, 8);
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid tar entry size.", exception);
        }
    }

    private static long paddingFor(long size) {
        long remainder = size % 512;
        return remainder == 0 ? 0 : 512 - remainder;
    }

    private static void copyExactly(InputStream input, OutputStream output, long size) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long remaining = size;
        while (remaining > 0) {
            int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (read == -1) {
                throw new IOException("Truncated tar entry.");
            }
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    private static void skipExactly(InputStream input, long bytes) throws IOException {
        long remaining = bytes;
        byte[] buffer = new byte[8 * 1024];
        while (remaining > 0) {
            int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (read == -1) {
                throw new IOException("Truncated tar archive.");
            }
            remaining -= read;
        }
    }

    record ReleaseAsset(String tag, String assetName, String downloadUrl, String sha256, long size) {
    }
}
