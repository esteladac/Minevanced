package dev.esteladac.minevanced.plugin.update;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Checksums {
    private static final Pattern SHA256_HEX = Pattern.compile("^[0-9a-fA-F]{64}$");

    private Checksums() {
    }

    public static String sha256Hex(Path file) throws IOException {
        MessageDigest digest = newDigest();
        byte[] buffer = new byte[64 * 1024];
        try (InputStream input = Files.newInputStream(file)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    public static String parseSha256Text(String text) {
        if (text == null) {
            throw new IllegalArgumentException("Empty checksum");
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Empty checksum");
        }
        String token = trimmed.split("\\s+")[0].trim();
        if (!SHA256_HEX.matcher(token).matches()) {
            throw new IllegalArgumentException("Invalid SHA-256 checksum: " + token);
        }
        return token.toLowerCase(Locale.ROOT);
    }

    public static String normalizeDigestHeader(String digest) {
        if (digest == null) {
            return null;
        }
        String value = digest.trim();
        if (value.regionMatches(true, 0, "sha256:", 0, 7)) {
            value = value.substring(7);
        }
        if (!SHA256_HEX.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid SHA-256 digest: " + digest);
        }
        return value.toLowerCase(Locale.ROOT);
    }

    public static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
