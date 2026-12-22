package dev.esteladac.minevanced.plugin.config;

public record Settings(
        Language language,
        boolean notifyAdminsOnJoin,
        PauseSettings pauseWhenEmpty,
        UpdaterSettings updater,
        WebSettings web,
        ResourcePackSettings resourcePack) {

    public static Settings defaults() {
        return new Settings(
                Language.EN,
                true,
                PauseSettings.defaults(),
                UpdaterSettings.defaults(),
                WebSettings.defaults(),
                ResourcePackSettings.defaults());
    }
}
