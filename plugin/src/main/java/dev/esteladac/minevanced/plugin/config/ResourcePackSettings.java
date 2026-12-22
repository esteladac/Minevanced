package dev.esteladac.minevanced.plugin.config;

public record ResourcePackSettings(
        boolean enabled,
        boolean offerOnJoin,
        boolean force,
        String url,
        String sha1) {

    public static ResourcePackSettings defaults() {
        return new ResourcePackSettings(true, true, false, "", "");
    }
}
