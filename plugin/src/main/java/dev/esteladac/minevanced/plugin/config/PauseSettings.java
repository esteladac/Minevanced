package dev.esteladac.minevanced.plugin.config;

public record PauseSettings(boolean enabled, int delaySeconds) {
    public static final int DEFAULT_DELAY_SECONDS = 1;

    public static PauseSettings defaults() {
        return new PauseSettings(true, DEFAULT_DELAY_SECONDS);
    }
}
