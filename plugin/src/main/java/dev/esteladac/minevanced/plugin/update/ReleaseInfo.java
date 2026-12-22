package dev.esteladac.minevanced.plugin.update;

public record ReleaseInfo(
        Version version,
        String tag,
        String jarName,
        String assetUrl,
        String checksumUrl,
        String digest,
        long size) {
}
