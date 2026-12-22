package dev.esteladac.minevanced.plugin.web;

import java.util.List;

public final class DashboardPermissions {
    public static final String DASHBOARD = "minevanced.dashboard";
    public static final String SETTINGS_GENERAL = "minevanced.dashboard.settings.general";
    public static final String SETTINGS_SERVER = "minevanced.dashboard.settings.server";
    public static final String SETTINGS_UPDATER = "minevanced.dashboard.settings.updater";
    public static final String SETTINGS_WEB = "minevanced.dashboard.settings.web";
    public static final String ACTIONS_RELOAD = "minevanced.dashboard.actions.reload";
    public static final String ACTIONS_UPDATE = "minevanced.dashboard.actions.update";

    public static final List<String> ALL = List.of(
            DASHBOARD,
            SETTINGS_GENERAL,
            SETTINGS_SERVER,
            SETTINGS_UPDATER,
            SETTINGS_WEB,
            ACTIONS_RELOAD,
            ACTIONS_UPDATE);

    private DashboardPermissions() {
    }
}
