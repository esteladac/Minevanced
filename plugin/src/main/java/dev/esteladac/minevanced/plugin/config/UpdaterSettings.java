package dev.esteladac.minevanced.plugin.config;

public record UpdaterSettings(
        boolean enabled,
        String repository,
        boolean checkOnStartup,
        int initialDelaySeconds,
        int checkIntervalMinutes,
        boolean autoDownload,
        boolean autoApply,
        boolean includePrereleases) {

    public static final String DEFAULT_REPOSITORY = "esteladac/Minevanced";

    public static UpdaterSettings defaults() {
        return new UpdaterSettings(
                true,
                DEFAULT_REPOSITORY,
                true,
                10,
                360,
                true,
                true,
                false);
    }

    public boolean hasValidRepository() {
        return repository != null && repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+");
    }
}
