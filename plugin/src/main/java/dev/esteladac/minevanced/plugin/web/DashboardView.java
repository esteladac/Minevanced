package dev.esteladac.minevanced.plugin.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.esteladac.minevanced.plugin.config.PauseSettings;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.config.UpdaterSettings;
import dev.esteladac.minevanced.plugin.config.WebSettings;

/**
 * Builds the JSON payload consumed by the dashboard. Only sections and actions
 * allowed by the session's permission snapshot are included.
 */
public final class DashboardView {
    private DashboardView() {
    }

    public static JsonObject build(Settings settings, DashboardIdentity identity,
                                   String csrfToken, RuntimeInfo runtime) {
        JsonObject root = new JsonObject();

        JsonObject user = new JsonObject();
        user.addProperty("name", identity.displayName());
        user.addProperty("id", identity.id());
        user.addProperty("console", identity.console());
        root.add("user", user);

        root.addProperty("language", settings.language().code());
        root.addProperty("csrfToken", csrfToken);

        JsonArray sections = new JsonArray();
        if (identity.has(DashboardPermissions.SETTINGS_GENERAL)) {
            sections.add(generalSection(settings));
        }
        if (identity.has(DashboardPermissions.SETTINGS_SERVER)) {
            sections.add(serverSection(settings.pauseWhenEmpty()));
        }
        if (identity.has(DashboardPermissions.SETTINGS_UPDATER)) {
            sections.add(updaterSection(settings.updater()));
        }
        if (identity.has(DashboardPermissions.SETTINGS_WEB)) {
            sections.add(webSection(settings.web()));
        }
        root.add("sections", sections);

        JsonArray actions = new JsonArray();
        if (identity.has(DashboardPermissions.ACTIONS_RELOAD)) {
            actions.add(action("reload"));
        }
        if (identity.has(DashboardPermissions.ACTIONS_UPDATE)) {
            actions.add(action("update-check"));
            actions.add(action("update-apply"));
        }
        root.add("actions", actions);

        JsonObject update = new JsonObject();
        update.addProperty("currentCoreVersion", runtime.currentCoreVersion());
        update.addProperty("pluginVersion", runtime.pluginVersion());
        putNullable(update, "latestVersion", runtime.latestVersion());
        update.addProperty("updateAvailable", runtime.updateAvailable());
        update.addProperty("restartRequired", runtime.restartRequired());
        putNullable(update, "lastError", runtime.lastError());
        root.add("update", update);

        JsonObject runtimeObject = new JsonObject();
        runtimeObject.addProperty("webEnabled", settings.web().enabled());
        runtimeObject.addProperty("webPort", runtime.boundPort());
        runtimeObject.addProperty("tunnelRunning", runtime.tunnelRunning());
        putNullable(runtimeObject, "tunnelUrl", runtime.tunnelUrl());
        runtimeObject.addProperty("activeSessions", runtime.activeSessions());
        runtimeObject.addProperty("pendingLinks", runtime.pendingLinks());
        runtimeObject.addProperty("serverPaused", runtime.serverPaused());
        root.add("runtime", runtimeObject);

        return root;
    }

    private static JsonObject generalSection(Settings settings) {
        JsonObject section = new JsonObject();
        section.addProperty("id", "general");
        section.addProperty("editable", true);

        JsonArray fields = new JsonArray();
        JsonObject language = field("language", "select", new JsonPrimitive(settings.language().code()));
        JsonArray options = new JsonArray();
        options.add("en");
        options.add("fr");
        language.add("options", options);
        fields.add(language);

        fields.add(field("notify-admins-on-join", "boolean",
                new JsonPrimitive(settings.notifyAdminsOnJoin())));
        section.add("fields", fields);
        return section;
    }

    private static JsonObject serverSection(PauseSettings pause) {
        JsonObject section = new JsonObject();
        section.addProperty("id", "server");
        section.addProperty("editable", true);

        JsonArray fields = new JsonArray();
        fields.add(field("pause-when-empty.enabled", "boolean", new JsonPrimitive(pause.enabled())));
        fields.add(numberField("pause-when-empty.delay-seconds", pause.delaySeconds(), 1, 86400));
        section.add("fields", fields);
        return section;
    }

    private static JsonObject updaterSection(UpdaterSettings updater) {
        JsonObject section = new JsonObject();
        section.addProperty("id", "updater");
        section.addProperty("editable", true);

        JsonArray fields = new JsonArray();
        fields.add(field("updater.enabled", "boolean", new JsonPrimitive(updater.enabled())));
        fields.add(field("updater.repository", "text", new JsonPrimitive(updater.repository())));
        fields.add(field("updater.check-on-startup", "boolean", new JsonPrimitive(updater.checkOnStartup())));
        fields.add(numberField("updater.initial-delay-seconds", updater.initialDelaySeconds(), 0, 86400));
        fields.add(numberField("updater.check-interval-minutes", updater.checkIntervalMinutes(), 1, 525600));
        fields.add(field("updater.auto-download", "boolean", new JsonPrimitive(updater.autoDownload())));
        fields.add(field("updater.auto-apply", "boolean", new JsonPrimitive(updater.autoApply())));
        fields.add(field("updater.include-prereleases", "boolean",
                new JsonPrimitive(updater.includePrereleases())));
        section.add("fields", fields);
        return section;
    }

    private static JsonObject webSection(WebSettings web) {
        JsonObject section = new JsonObject();
        section.addProperty("id", "web");
        section.addProperty("editable", false);
        section.addProperty("note", "section.web.note");

        JsonArray fields = new JsonArray();
        fields.add(field("web.enabled", "boolean", new JsonPrimitive(web.enabled())));
        fields.add(field("web.bind-address", "text", new JsonPrimitive(web.bindAddress())));
        fields.add(numberField("web.port", web.port(), 1, 65535));
        fields.add(numberField("web.link-ttl-minutes", web.linkTtlMinutes(), 1, 1440));
        fields.add(numberField("web.session-ttl-minutes", web.sessionTtlMinutes(), 1, 10080));
        fields.add(field("web.tunnel.auto-download", "boolean",
                new JsonPrimitive(web.autoDownloadCloudflared())));
        fields.add(field("web.tunnel.cloudflared-path", "text", new JsonPrimitive(web.cloudflaredPath())));
        section.add("fields", fields);
        return section;
    }

    private static JsonObject field(String key, String type, JsonElement value) {
        JsonObject field = new JsonObject();
        field.addProperty("key", key);
        field.addProperty("type", type);
        field.add("value", value == null ? JsonNull.INSTANCE : value);
        return field;
    }

    private static JsonObject numberField(String key, int value, int min, int max) {
        JsonObject field = field(key, "number", new JsonPrimitive(value));
        field.addProperty("min", min);
        field.addProperty("max", max);
        return field;
    }

    private static JsonObject action(String id) {
        JsonObject action = new JsonObject();
        action.addProperty("id", id);
        return action;
    }

    private static void putNullable(JsonObject object, String key, String value) {
        if (value == null) {
            object.add(key, JsonNull.INSTANCE);
        } else {
            object.addProperty(key, value);
        }
    }

    public record RuntimeInfo(
            String pluginVersion,
            String currentCoreVersion,
            String latestVersion,
            boolean updateAvailable,
            boolean restartRequired,
            String lastError,
            int boundPort,
            boolean tunnelRunning,
            String tunnelUrl,
            int activeSessions,
            int pendingLinks,
            boolean serverPaused) {
    }
}
