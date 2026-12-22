package dev.esteladac.minevanced.api;

/**
 * Update information exposed to core listeners.
 */
public record UpdateNotice(String currentVersion, String latestVersion, boolean restartRequired) {
}
