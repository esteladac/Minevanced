package dev.esteladac.minevanced.plugin.config;

public record Settings(
        Language language,
        boolean notifyAdminsOnJoin,
        UpdaterSettings updater) {

    public static Settings defaults() {
        return new Settings(Language.EN, true, UpdaterSettings.defaults());
    }
}
