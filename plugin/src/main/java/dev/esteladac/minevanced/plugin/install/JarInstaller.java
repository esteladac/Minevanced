package dev.esteladac.minevanced.plugin.install;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Logger;

/**
 * Handles safe jar file replacement on disk.
 */
public final class JarInstaller {
    private final Logger logger;

    public JarInstaller(Logger logger) {
        this.logger = logger;
    }

    /**
     * Replaces the live plugin jar. Works on Linux while the JVM keeps the old
     * file open; on platforms where the file is locked this returns false and
     * the hot-swapped runtime copy remains active.
     */
    public boolean installMainJar(Path targetJar, Path sourceJar) {
        if (targetJar == null || sourceJar == null || !Files.isRegularFile(sourceJar)) {
            return false;
        }
        Path temporary = null;
        try {
            Path parent = targetJar.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            temporary = Files.createTempFile(parent, ".Minevanced-install-", ".tmp");
            Files.copy(sourceJar, temporary, StandardCopyOption.REPLACE_EXISTING);
            moveAtomically(temporary, targetJar);
            temporary = null;
            return true;
        } catch (IOException exception) {
            logger.warning("Could not replace plugin jar " + targetJar + ": " + exception.getMessage());
            return false;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static void copyAtomically(Path source, Path target) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = Files.createTempFile(parent, ".Minevanced-copy-", ".tmp");
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            moveAtomically(temporary, target);
            temporary = null;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
