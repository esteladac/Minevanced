package dev.esteladac.minevanced.plugin.config;

import dev.esteladac.minevanced.plugin.util.YamlFiles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * Reads config.yml without depending on a running Bukkit server.
 */
public final class ConfigLoader {
    private ConfigLoader() {
    }

    public static Settings load(Path configFile, Logger logger) {
        Settings defaults = Settings.defaults();
        if (!Files.isRegularFile(configFile)) {
            return defaults;
        }

        Map<String, Object> root;
        try {
            root = YamlFiles.load(configFile);
        } catch (Exception exception) {
            logger.warning("Could not read config.yml, using defaults: " + exception.getMessage());
            return defaults;
        }

        Language language = defaults.language();
        Optional<Language> parsedLanguage = Language.fromCode(string(root, "language", language.code()));
        if (parsedLanguage.isPresent()) {
            language = parsedLanguage.get();
        } else {
            logger.warning("Unknown language '" + string(root, "language", language.code())
                    + "' in config.yml; falling back to English.");
        }

        boolean notifyAdminsOnJoin = bool(root, "notify-admins-on-join", defaults.notifyAdminsOnJoin());

        PauseSettings pauseDefaults = PauseSettings.defaults();
        boolean pauseEnabled = bool(root, "pause-when-empty.enabled", pauseDefaults.enabled());
        int pauseDelay = clamp(integer(root, "pause-when-empty.delay-seconds", pauseDefaults.delaySeconds()),
                1, 86400);
        PauseSettings pauseWhenEmpty = new PauseSettings(pauseEnabled, pauseDelay);

        UpdaterSettings updaterDefaults = UpdaterSettings.defaults();
        boolean updaterEnabled = bool(root, "updater.enabled", updaterDefaults.enabled());

        String repository = string(root, "updater.repository", updaterDefaults.repository()).trim();
        if (!repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
            logger.warning("Invalid updater.repository '" + repository
                    + "' in config.yml; falling back to " + updaterDefaults.repository() + ".");
            repository = updaterDefaults.repository();
        }

        boolean checkOnStartup = bool(root, "updater.check-on-startup", updaterDefaults.checkOnStartup());
        int initialDelay = Math.max(0, integer(root, "updater.initial-delay-seconds", updaterDefaults.initialDelaySeconds()));
        int interval = Math.max(1, integer(root, "updater.check-interval-minutes", updaterDefaults.checkIntervalMinutes()));
        boolean autoDownload = bool(root, "updater.auto-download", updaterDefaults.autoDownload());
        boolean autoApply = bool(root, "updater.auto-apply", updaterDefaults.autoApply());
        boolean includePrereleases = bool(root, "updater.include-prereleases", updaterDefaults.includePrereleases());

        UpdaterSettings updater = new UpdaterSettings(
                updaterEnabled,
                repository,
                checkOnStartup,
                initialDelay,
                interval,
                autoDownload,
                autoApply,
                includePrereleases);

        WebSettings webDefaults = WebSettings.defaults();
        boolean webEnabled = bool(root, "web.enabled", webDefaults.enabled());

        String bindAddress = string(root, "web.bind-address", webDefaults.bindAddress()).trim();
        if (bindAddress.isEmpty() || bindAddress.chars().anyMatch(Character::isWhitespace)) {
            logger.warning("Invalid web.bind-address '" + bindAddress
                    + "' in config.yml; falling back to " + webDefaults.bindAddress() + ".");
            bindAddress = webDefaults.bindAddress();
        }

        int port = integer(root, "web.port", webDefaults.port());
        if (port < 1 || port > 65535) {
            logger.warning("Invalid web.port '" + port + "' in config.yml; falling back to "
                    + webDefaults.port() + ".");
            port = webDefaults.port();
        }

        int linkTtl = clamp(integer(root, "web.link-ttl-minutes", webDefaults.linkTtlMinutes()), 1, 1440);
        int sessionTtl = clamp(integer(root, "web.session-ttl-minutes", webDefaults.sessionTtlMinutes()), 1, 10080);

        String cloudflaredPath = string(root, "web.tunnel.cloudflared-path", webDefaults.cloudflaredPath()).trim();
        if (cloudflaredPath.isEmpty()) {
            cloudflaredPath = webDefaults.cloudflaredPath();
        }
        boolean autoDownloadCloudflared = bool(root, "web.tunnel.auto-download",
                webDefaults.autoDownloadCloudflared());

        WebSettings web = new WebSettings(
                webEnabled,
                bindAddress,
                port,
                linkTtl,
                sessionTtl,
                autoDownloadCloudflared,
                cloudflaredPath);

        ResourcePackSettings packDefaults = ResourcePackSettings.defaults();
        boolean packEnabled = bool(root, "resource-pack.enabled", packDefaults.enabled());
        boolean packOfferOnJoin = bool(root, "resource-pack.offer-on-join", packDefaults.offerOnJoin());
        boolean packForce = bool(root, "resource-pack.force", packDefaults.force());
        String packUrl = string(root, "resource-pack.url", packDefaults.url()).trim();
        if (!packUrl.isEmpty() && !packUrl.startsWith("https://") && !packUrl.startsWith("http://")) {
            logger.warning("Invalid resource-pack.url '" + packUrl
                    + "': only http(s) URLs are supported; falling back to the release asset.");
            packUrl = "";
        }
        String packSha1 = string(root, "resource-pack.sha1", packDefaults.sha1()).trim();
        if (!packSha1.isEmpty() && !packSha1.matches("[0-9a-fA-F]{40}")) {
            logger.warning("Invalid resource-pack.sha1 (expected 40 hex characters); using the bundled hash.");
            packSha1 = "";
        }
        ResourcePackSettings resourcePack = new ResourcePackSettings(
                packEnabled, packOfferOnJoin, packForce, packUrl, packSha1);

        return new Settings(language, notifyAdminsOnJoin, pauseWhenEmpty, updater, web, resourcePack);
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static String string(Map<String, Object> root, String path, String fallback) {
        Object value = YamlFiles.get(root, path);
        return value == null ? fallback : String.valueOf(value);
    }

    private static boolean bool(Map<String, Object> root, String path, boolean fallback) {
        Object value = YamlFiles.get(root, path);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value == null) {
            return fallback;
        }
        String raw = String.valueOf(value).trim();
        if (raw.equalsIgnoreCase("true")) {
            return true;
        }
        if (raw.equalsIgnoreCase("false")) {
            return false;
        }
        return fallback;
    }

    private static int integer(Map<String, Object> root, String path, int fallback) {
        Object value = YamlFiles.get(root, path);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
