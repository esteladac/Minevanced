package dev.esteladac.minevanced.plugin.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.esteladac.minevanced.plugin.config.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DashboardViewTest {
    private static final DashboardView.RuntimeInfo RUNTIME = new DashboardView.RuntimeInfo(
            "0.3.0", "0.3.0", "0.3.1", true, false, null, 8765, false, null, 0, 0, true);

    @Test
    void moderatorOnlyReceivesGeneralSectionAndNoAdminActions() {
        DashboardIdentity moderator = new DashboardIdentity("id", "Moderator", false, Set.of(
                DashboardPermissions.DASHBOARD,
                DashboardPermissions.SETTINGS_GENERAL,
                DashboardPermissions.ACTIONS_RELOAD));
        JsonObject view = DashboardView.build(Settings.defaults(), moderator, "csrf", RUNTIME);

        assertEquals(List.of("general"), sectionIds(view));
        assertEquals(List.of("reload"), actionIds(view));
        assertFalse(view.toString().contains("updater.repository"));
        assertFalse(view.toString().contains("cloudflared"));
        assertEquals("csrf", view.get("csrfToken").getAsString());
        assertEquals("en", view.get("language").getAsString());
    }

    @Test
    void adminWithAllPermissionsReceivesAllSectionsAndActions() {
        DashboardIdentity admin = new DashboardIdentity("console", "CONSOLE", true, Set.of(
                DashboardPermissions.DASHBOARD,
                DashboardPermissions.SETTINGS_GENERAL,
                DashboardPermissions.SETTINGS_SERVER,
                DashboardPermissions.SETTINGS_UPDATER,
                DashboardPermissions.SETTINGS_WEB,
                DashboardPermissions.ACTIONS_RELOAD,
                DashboardPermissions.ACTIONS_UPDATE));
        JsonObject view = DashboardView.build(Settings.defaults(), admin, "csrf", RUNTIME);

        assertEquals(List.of("general", "server", "updater", "web"), sectionIds(view));
        assertTrue(view.getAsJsonObject("runtime").get("serverPaused").getAsBoolean());
        assertEquals(List.of("reload", "update-check", "update-apply"), actionIds(view));
        assertTrue(view.toString().contains("updater.repository"));
        assertTrue(view.toString().contains("cloudflared"));
        JsonObject webSection = findSection(view, "web");
        assertFalse(webSection.get("editable").getAsBoolean());
    }

    @Test
    void userWithoutSectionPermissionsReceivesNoSectionsOrActions() {
        DashboardIdentity basic = new DashboardIdentity("id", "Viewer", false,
                Set.of(DashboardPermissions.DASHBOARD));
        JsonObject view = DashboardView.build(Settings.defaults(), basic, "csrf", RUNTIME);
        assertEquals(List.of(), sectionIds(view));
        assertEquals(List.of(), actionIds(view));
    }

    private static List<String> sectionIds(JsonObject view) {
        List<String> ids = new ArrayList<>();
        JsonArray sections = view.getAsJsonArray("sections");
        for (int i = 0; i < sections.size(); i++) {
            ids.add(sections.get(i).getAsJsonObject().get("id").getAsString());
        }
        return ids;
    }

    private static List<String> actionIds(JsonObject view) {
        List<String> ids = new ArrayList<>();
        JsonArray actions = view.getAsJsonArray("actions");
        for (int i = 0; i < actions.size(); i++) {
            ids.add(actions.get(i).getAsJsonObject().get("id").getAsString());
        }
        return ids;
    }

    private static JsonObject findSection(JsonObject view, String id) {
        for (var element : view.getAsJsonArray("sections")) {
            JsonObject section = element.getAsJsonObject();
            if (section.get("id").getAsString().equals(id)) {
                return section;
            }
        }
        throw new AssertionError("Missing section " + id);
    }
}
