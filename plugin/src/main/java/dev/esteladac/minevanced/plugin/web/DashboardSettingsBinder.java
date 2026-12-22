package dev.esteladac.minevanced.plugin.web;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.esteladac.minevanced.plugin.config.Language;
import dev.esteladac.minevanced.plugin.config.PauseSettings;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.config.UpdaterSettings;
import java.util.Map;
import java.util.Set;

/**
 * Validates and applies dashboard setting changes against the permission
 * snapshot of the dashboard session.
 */
public final class DashboardSettingsBinder {
    private static final Map<String, FieldRule> FIELDS = Map.ofEntries(
            Map.entry("language", new FieldRule(DashboardPermissions.SETTINGS_GENERAL, false)),
            Map.entry("notify-admins-on-join", new FieldRule(DashboardPermissions.SETTINGS_GENERAL, false)),
            Map.entry("pause-when-empty.enabled", new FieldRule(DashboardPermissions.SETTINGS_SERVER, false)),
            Map.entry("pause-when-empty.delay-seconds", new FieldRule(DashboardPermissions.SETTINGS_SERVER, false)),
            Map.entry("updater.enabled", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.repository", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.check-on-startup", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.initial-delay-seconds", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.check-interval-minutes", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.auto-download", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.auto-apply", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("updater.include-prereleases", new FieldRule(DashboardPermissions.SETTINGS_UPDATER, false)),
            Map.entry("web.enabled", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)),
            Map.entry("web.bind-address", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)),
            Map.entry("web.port", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)),
            Map.entry("web.link-ttl-minutes", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)),
            Map.entry("web.session-ttl-minutes", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)),
            Map.entry("web.tunnel.auto-download", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)),
            Map.entry("web.tunnel.cloudflared-path", new FieldRule(DashboardPermissions.SETTINGS_WEB, true)));

    private DashboardSettingsBinder() {
    }

    public static Settings apply(Settings current, Set<String> grantedPermissions, JsonObject values)
            throws ValidationException {
        Language language = current.language();
        boolean notifyAdminsOnJoin = current.notifyAdminsOnJoin();
        PauseSettings pause = current.pauseWhenEmpty();
        UpdaterSettings updater = current.updater();

        for (Map.Entry<String, JsonElement> entry : values.entrySet()) {
            String key = entry.getKey();
            JsonElement value = entry.getValue();
            FieldRule rule = FIELDS.get(key);
            if (rule == null) {
                throw new ValidationException(400, "unknown_setting", "Unknown setting: " + key);
            }
            if (!grantedPermissions.contains(rule.permission())) {
                throw new ValidationException(403, "forbidden", "You do not have permission to change " + key + ".");
            }
            if (rule.readOnly()) {
                throw new ValidationException(400, "read_only", "Setting is read-only in the dashboard: " + key);
            }

            switch (key) {
                case "language" -> {
                    String raw = string(value, key).trim().toLowerCase();
                    language = Language.fromCode(raw).orElseThrow(() ->
                            new ValidationException(400, "invalid_value", "Language must be 'en' or 'fr'."));
                }
                case "notify-admins-on-join" -> notifyAdminsOnJoin = bool(value, key);
                case "pause-when-empty.enabled" -> pause = new PauseSettings(bool(value, key), pause.delaySeconds());
                case "pause-when-empty.delay-seconds" -> pause = new PauseSettings(
                        pause.enabled(), integer(value, key, 1, 86400));
                case "updater.enabled" -> updater = new UpdaterSettings(
                        bool(value, key), updater.repository(), updater.checkOnStartup(),
                        updater.initialDelaySeconds(), updater.checkIntervalMinutes(),
                        updater.autoDownload(), updater.autoApply(), updater.includePrereleases());
                case "updater.repository" -> {
                    String repository = string(value, key).trim();
                    if (!repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
                        throw new ValidationException(400, "invalid_value",
                                "Repository must use the owner/name format.");
                    }
                    updater = new UpdaterSettings(
                            updater.enabled(), repository, updater.checkOnStartup(),
                            updater.initialDelaySeconds(), updater.checkIntervalMinutes(),
                            updater.autoDownload(), updater.autoApply(), updater.includePrereleases());
                }
                case "updater.check-on-startup" -> updater = new UpdaterSettings(
                        updater.enabled(), updater.repository(), bool(value, key),
                        updater.initialDelaySeconds(), updater.checkIntervalMinutes(),
                        updater.autoDownload(), updater.autoApply(), updater.includePrereleases());
                case "updater.initial-delay-seconds" -> updater = new UpdaterSettings(
                        updater.enabled(), updater.repository(), updater.checkOnStartup(),
                        integer(value, key, 0, 86400), updater.checkIntervalMinutes(),
                        updater.autoDownload(), updater.autoApply(), updater.includePrereleases());
                case "updater.check-interval-minutes" -> updater = new UpdaterSettings(
                        updater.enabled(), updater.repository(), updater.checkOnStartup(),
                        updater.initialDelaySeconds(), integer(value, key, 1, 525600),
                        updater.autoDownload(), updater.autoApply(), updater.includePrereleases());
                case "updater.auto-download" -> updater = new UpdaterSettings(
                        updater.enabled(), updater.repository(), updater.checkOnStartup(),
                        updater.initialDelaySeconds(), updater.checkIntervalMinutes(),
                        bool(value, key), updater.autoApply(), updater.includePrereleases());
                case "updater.auto-apply" -> updater = new UpdaterSettings(
                        updater.enabled(), updater.repository(), updater.checkOnStartup(),
                        updater.initialDelaySeconds(), updater.checkIntervalMinutes(),
                        updater.autoDownload(), bool(value, key), updater.includePrereleases());
                case "updater.include-prereleases" -> updater = new UpdaterSettings(
                        updater.enabled(), updater.repository(), updater.checkOnStartup(),
                        updater.initialDelaySeconds(), updater.checkIntervalMinutes(),
                        updater.autoDownload(), updater.autoApply(), bool(value, key));
                default -> throw new ValidationException(400, "unknown_setting", "Unknown setting: " + key);
            }
        }

        return new Settings(language, notifyAdminsOnJoin, pause, updater, current.web(),
                current.resourcePack());
    }

    private static String string(JsonElement value, String key) throws ValidationException {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new ValidationException(400, "invalid_value", "Setting must be a string: " + key);
        }
        return value.getAsString();
    }

    private static boolean bool(JsonElement value, String key) throws ValidationException {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new ValidationException(400, "invalid_value", "Setting must be a boolean: " + key);
        }
        return value.getAsBoolean();
    }

    private static int integer(JsonElement value, String key, int min, int max) throws ValidationException {
        if (value == null || !value.isJsonPrimitive()) {
            throw new ValidationException(400, "invalid_value", "Setting must be an integer: " + key);
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (!primitive.isNumber()) {
            throw new ValidationException(400, "invalid_value", "Setting must be an integer: " + key);
        }
        double number;
        try {
            number = primitive.getAsDouble();
        } catch (RuntimeException exception) {
            throw new ValidationException(400, "invalid_value", "Setting must be an integer: " + key);
        }
        if (Double.isNaN(number) || Double.isInfinite(number) || number != Math.rint(number)) {
            throw new ValidationException(400, "invalid_value", "Setting must be an integer: " + key);
        }
        if (number < min || number > max) {
            throw new ValidationException(400, "invalid_value",
                    "Setting " + key + " must be between " + min + " and " + max + ".");
        }
        return (int) number;
    }

    private record FieldRule(String permission, boolean readOnly) {
    }

    public static final class ValidationException extends Exception {
        private final int status;
        private final String code;

        public ValidationException(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }

        public int status() {
            return status;
        }

        public String code() {
            return code;
        }
    }
}
