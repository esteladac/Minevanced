package dev.esteladac.minevanced.plugin.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writes config.yml while keeping the documented structure and comments.
 */
public final class ConfigWriter {
    private ConfigWriter() {
    }

    public static void write(Path configFile, Settings settings) throws IOException {
        UpdaterSettings updater = settings.updater();
        WebSettings web = settings.web();
        PauseSettings pause = settings.pauseWhenEmpty();
        ResourcePackSettings pack = settings.resourcePack();

        String content = """
                # Language of player-facing messages, command responses and the dashboard.
                # Available values: en (English, default), fr (French).
                language: %s

                # Notify administrators with minevanced.admin when they join and an update is known.
                notify-admins-on-join: %s

                pause-when-empty:
                  # Freeze world simulation while no players are connected, and resume when someone connects.
                  enabled: %s
                  # Seconds without players before pausing world simulation (minimum 1).
                  delay-seconds: %d

                updater:
                  # Check GitHub Releases for updates and download/apply them automatically.
                  enabled: %s
                  # GitHub repository in "owner/name" format. The repository must be public.
                  repository: %s
                  check-on-startup: %s
                  # Delay before the startup check, in seconds.
                  initial-delay-seconds: %d
                  # Interval between automatic checks, in minutes.
                  check-interval-minutes: %d
                  # Download newer releases automatically.
                  auto-download: %s
                  # Apply newer releases automatically (hot-swaps the core when possible).
                  auto-apply: %s
                  # Include pre-releases. Beta builds that require a newer bootstrap are staged for restart.
                  include-prereleases: %s

                web:
                  # Start the local dashboard web server when the plugin is enabled.
                  enabled: %s
                  # Local address the dashboard HTTP server binds to. Keep 127.0.0.1 unless you know why.
                  bind-address: %s
                  # Local port used by the dashboard HTTP server (the tunnel forwards to it).
                  port: %d
                  # Lifetime of a single-use dashboard link, in minutes.
                  link-ttl-minutes: %d
                  # Dashboard session lifetime (idle timeout), in minutes.
                  session-ttl-minutes: %d
                  tunnel:
                    # Download the official cloudflared binary into plugins/Minevanced/tunnel/
                    # when no usable executable is found.
                    auto-download: %s
                    # Cloudflare cloudflared executable (name on PATH, absolute path, or "auto"
                    # to force the auto-downloaded binary in plugins/Minevanced/tunnel/).
                    cloudflared-path: %s

                resource-pack:
                  # Offer the optional Minevanced resource pack (styled chest GUI) to players.
                  enabled: %s
                  # Send the pack offer when a player joins (players can decline).
                  offer-on-join: %s
                  # Keep false for an optional pack; true forces clients to accept it.
                  force: %s
                  # Empty = use the GitHub release asset for this Minevanced version.
                  url: %s
                  # Empty = use the SHA-1 bundled at build time for the release asset.
                  sha1: %s
                """.formatted(
                settings.language().code(),
                settings.notifyAdminsOnJoin(),
                pause.enabled(),
                pause.delaySeconds(),
                updater.enabled(),
                quote(updater.repository()),
                updater.checkOnStartup(),
                updater.initialDelaySeconds(),
                updater.checkIntervalMinutes(),
                updater.autoDownload(),
                updater.autoApply(),
                updater.includePrereleases(),
                web.enabled(),
                quote(web.bindAddress()),
                web.port(),
                web.linkTtlMinutes(),
                web.sessionTtlMinutes(),
                web.autoDownloadCloudflared(),
                quote(web.cloudflaredPath()),
                pack.enabled(),
                pack.offerOnJoin(),
                pack.force(),
                quote(pack.url()),
                quote(pack.sha1()));

        Path parent = configFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = Files.createTempFile(parent, ".Minevanced-config-", ".tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, configFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, configFile, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static String quote(String value) {
        String safe = value == null ? "" : value;
        return "'" + safe.replace("'", "''") + "'";
    }
}
