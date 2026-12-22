package dev.esteladac.minevanced.plugin.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.esteladac.minevanced.plugin.config.Language;
import dev.esteladac.minevanced.plugin.config.Settings;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DashboardSettingsBinderTest {
    private static final Set<String> MODERATOR_PERMISSIONS = Set.of(
            DashboardPermissions.DASHBOARD,
            DashboardPermissions.SETTINGS_GENERAL);
    private static final Set<String> ADMIN_PERMISSIONS = Set.of(
            DashboardPermissions.DASHBOARD,
            DashboardPermissions.SETTINGS_GENERAL,
            DashboardPermissions.SETTINGS_SERVER,
            DashboardPermissions.SETTINGS_UPDATER,
            DashboardPermissions.SETTINGS_WEB,
            DashboardPermissions.ACTIONS_RELOAD,
            DashboardPermissions.ACTIONS_UPDATE);

    @Test
    void moderatorCanEditGeneralSettingsOnly() throws Exception {
        Settings current = Settings.defaults();
        JsonObject values = json("{\"language\":\"fr\",\"notify-admins-on-join\":false}");
        Settings updated = DashboardSettingsBinder.apply(current, MODERATOR_PERMISSIONS, values);

        assertEquals(Language.FR, updated.language());
        assertFalse(updated.notifyAdminsOnJoin());
        assertEquals(current.updater(), updated.updater());
        assertEquals(current.web(), updated.web());
    }

    @Test
    void moderatorCannotEditAdminSettings() {
        Settings current = Settings.defaults();
        JsonObject values = json("{\"updater.enabled\":false}");
        DashboardSettingsBinder.ValidationException exception = assertThrows(
                DashboardSettingsBinder.ValidationException.class,
                () -> DashboardSettingsBinder.apply(current, MODERATOR_PERMISSIONS, values));
        assertEquals(403, exception.status());
        assertEquals("forbidden", exception.code());

        DashboardSettingsBinder.ValidationException webException = assertThrows(
                DashboardSettingsBinder.ValidationException.class,
                () -> DashboardSettingsBinder.apply(current, MODERATOR_PERMISSIONS,
                        json("{\"web.port\":9000}")));
        assertEquals(403, webException.status());

        DashboardSettingsBinder.ValidationException pauseException = assertThrows(
                DashboardSettingsBinder.ValidationException.class,
                () -> DashboardSettingsBinder.apply(current, MODERATOR_PERMISSIONS,
                        json("{\"pause-when-empty.enabled\":false}")));
        assertEquals(403, pauseException.status());
    }

    @Test
    void adminCanEditServerPauseSettings() throws Exception {
        Settings current = Settings.defaults();
        Settings updated = DashboardSettingsBinder.apply(current, ADMIN_PERMISSIONS,
                json("{\"pause-when-empty.enabled\":false,\"pause-when-empty.delay-seconds\":45}"));
        assertFalse(updated.pauseWhenEmpty().enabled());
        assertEquals(45, updated.pauseWhenEmpty().delaySeconds());
        assertEquals(current.web(), updated.web());
        assertEquals(current.updater(), updated.updater());
    }

    @Test
    void adminCanEditUpdaterSettingsAndWebFieldsAreReadOnly() throws Exception {
        Settings current = Settings.defaults();
        JsonObject values = json("""
                {
                  "updater.enabled": false,
                  "updater.repository": "someone/Plugin",
                  "updater.check-on-startup": false,
                  "updater.initial-delay-seconds": 0,
                  "updater.check-interval-minutes": 15,
                  "updater.auto-download": false,
                  "updater.auto-apply": false,
                  "updater.include-prereleases": true
                }
                """);
        Settings updated = DashboardSettingsBinder.apply(current, ADMIN_PERMISSIONS, values);
        assertFalse(updated.updater().enabled());
        assertEquals("someone/Plugin", updated.updater().repository());
        assertFalse(updated.updater().checkOnStartup());
        assertEquals(0, updated.updater().initialDelaySeconds());
        assertEquals(15, updated.updater().checkIntervalMinutes());
        assertFalse(updated.updater().autoDownload());
        assertFalse(updated.updater().autoApply());
        assertTrue(updated.updater().includePrereleases());
        assertEquals(current.web(), updated.web());

        DashboardSettingsBinder.ValidationException readOnly = assertThrows(
                DashboardSettingsBinder.ValidationException.class,
                () -> DashboardSettingsBinder.apply(current, ADMIN_PERMISSIONS, json("{\"web.port\":9000}")));
        assertEquals(400, readOnly.status());
        assertEquals("read_only", readOnly.code());
    }

    @Test
    void rejectsInvalidValuesAndUnknownFields() {
        Settings current = Settings.defaults();
        assertValidation(400, "invalid_value", current, "{\"updater.repository\":\"not a repo\"}");
        assertValidation(400, "invalid_value", current, "{\"language\":\"de\"}");
        assertValidation(400, "invalid_value", current, "{\"updater.initial-delay-seconds\":-1}");
        assertValidation(400, "invalid_value", current, "{\"updater.check-interval-minutes\":0}");
        assertValidation(400, "invalid_value", current, "{\"updater.check-interval-minutes\":1.5}");
        assertValidation(400, "invalid_value", current, "{\"updater.enabled\":\"yes\"}");
        assertValidation(400, "invalid_value", current, "{\"pause-when-empty.delay-seconds\":0}");
        assertValidation(400, "unknown_setting", current, "{\"does.not.exist\":true}");
    }

    private static void assertValidation(int status, String code, Settings current, String json) {
        DashboardSettingsBinder.ValidationException exception = assertThrows(
                DashboardSettingsBinder.ValidationException.class,
                () -> DashboardSettingsBinder.apply(current, ADMIN_PERMISSIONS, json(json)));
        assertEquals(status, exception.status());
        assertEquals(code, exception.code());
    }

    private static JsonObject json(String raw) {
        return JsonParser.parseString(raw).getAsJsonObject();
    }
}
