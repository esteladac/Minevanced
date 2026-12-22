package dev.esteladac.minevanced.plugin.core;

import dev.esteladac.minevanced.api.CoreApi;
import dev.esteladac.minevanced.api.CoreHost;
import dev.esteladac.minevanced.api.MinevancedCore;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.install.JarInstaller;
import dev.esteladac.minevanced.plugin.update.JarInfo;
import dev.esteladac.minevanced.plugin.update.JarValidator;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Owns the hot-swappable core lifecycle: runtime jar selection, classloader
 * creation, activation and atomic swap with rollback.
 */
public final class CoreManager {
    private static final int KEEP_RUNTIME_JARS = 3;

    private final MinevancedPlugin plugin;
    private final Logger logger;
    private final CoreHost host;
    private final Path runtimeDirectory;
    private volatile LoadedCore current;
    private volatile boolean shuttingDown;

    public CoreManager(MinevancedPlugin plugin, CoreHost host) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.host = host;
        this.runtimeDirectory = plugin.getDataFolder().toPath().resolve("runtime");
    }

    public void start() throws Exception {
        Files.createDirectories(runtimeDirectory);
        Path ownJar = plugin.jarPath();
        if (ownJar == null) {
            throw new IllegalStateException("Minevanced must run from a packaged plugin jar to enable hot-swapping.");
        }

        JarInfo ownInfo = JarValidator.readInfo(ownJar);
        Path ownRuntime = runtimeJar(ownInfo);
        JarInstaller.copyAtomically(ownJar, ownRuntime);

        List<Candidate> candidates = new ArrayList<>();
        try (Stream<Path> files = Files.list(runtimeDirectory)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().startsWith("Minevanced-"))
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .forEach(path -> {
                        try {
                            JarInfo info = JarValidator.readInfo(path);
                            if (info.coreApi() <= CoreApi.VERSION) {
                                candidates.add(new Candidate(path, info));
                            } else {
                                logger.info("Skipping " + path.getFileName() + ": requires core API "
                                        + info.coreApi() + " but bootstrap provides " + CoreApi.VERSION + ".");
                            }
                        } catch (Exception exception) {
                            logger.warning("Ignoring invalid runtime jar " + path.getFileName() + ": "
                                    + exception.getMessage());
                        }
                    });
        }

        candidates.sort(Comparator.comparing((Candidate candidate) -> candidate.info().version()).reversed());

        Throwable lastError = null;
        for (Candidate candidate : candidates) {
            try {
                LoadedCore loaded = loadAndEnable(candidate.path(), candidate.info());
                current = loaded;
                lastError = null;
                break;
            } catch (Throwable throwable) {
                lastError = throwable;
                logger.log(Level.WARNING, "Failed to load core from " + candidate.path().getFileName()
                        + ": " + throwable.getMessage(), throwable);
            }
        }

        if (current == null) {
            throw new IllegalStateException("No compatible Minevanced core could be loaded.", lastError);
        }

        cleanupRuntimeJars(current.jarPath());
        logger.info("Loaded Minevanced core " + current.version() + " from " + current.jarPath().getFileName() + ".");
    }

    public String currentVersion() {
        LoadedCore loaded = current;
        if (loaded != null) {
            return loaded.version();
        }
        return plugin.getPluginMeta().getVersion();
    }

    public Path currentJar() {
        LoadedCore loaded = current;
        return loaded == null ? null : loaded.jarPath();
    }

    public boolean reloadCore() {
        LoadedCore loaded = current;
        if (loaded == null) {
            return false;
        }
        try {
            loaded.core().reload();
            return true;
        } catch (Throwable throwable) {
            logger.log(Level.WARNING, "Core reload failed", throwable);
            return false;
        }
    }

    public CompletableFuture<SwapResult> hotSwap(Path downloadedJar, JarInfo info) {
        CompletableFuture<SwapResult> future = new CompletableFuture<>();
        if (shuttingDown || !plugin.isEnabled()) {
            future.complete(SwapResult.failed("Plugin is disabling."));
            return future;
        }
        if (info.coreApi() > CoreApi.VERSION) {
            future.complete(SwapResult.restartRequired("Core requires API " + info.coreApi()
                    + " but bootstrap provides " + CoreApi.VERSION + "."));
            return future;
        }
        try {
            plugin.getServer().getGlobalRegionScheduler().execute(plugin, () -> {
                try {
                    future.complete(performSwap(downloadedJar, info));
                } catch (Throwable throwable) {
                    logger.log(Level.SEVERE, "Unexpected error during core hot-swap", throwable);
                    future.complete(SwapResult.failed(throwable.getMessage() == null
                            ? throwable.toString() : throwable.getMessage()));
                }
            });
        } catch (RuntimeException exception) {
            future.complete(SwapResult.failed("Could not schedule hot-swap: " + exception.getMessage()));
        }
        return future;
    }

    public void shutdown() {
        shuttingDown = true;
        LoadedCore loaded = current;
        current = null;
        if (loaded != null) {
            deactivate(loaded);
        }
    }

    private SwapResult performSwap(Path downloadedJar, JarInfo info) {
        if (shuttingDown || !plugin.isEnabled()) {
            return SwapResult.failed("Plugin is disabling.");
        }
        LoadedCore previous = current;
        if (previous == null) {
            return SwapResult.failed("No active core to replace.");
        }
        if (downloadedJar == null || !Files.isRegularFile(downloadedJar)) {
            return SwapResult.failed("Downloaded update jar is missing.");
        }

        Path targetRuntime = runtimeJar(info);
        if (targetRuntime.equals(previous.jarPath())) {
            return SwapResult.failed("Version " + info.version() + " is already the active runtime.");
        }

        try {
            JarInstaller.copyAtomically(downloadedJar, targetRuntime);
        } catch (IOException exception) {
            return SwapResult.failed("Could not stage runtime jar: " + exception.getMessage());
        }

        deactivate(previous);
        plugin.languageManager().reload(plugin.settings().language(), targetRuntime);

        LoadedCore replacement;
        try {
            replacement = loadAndEnable(targetRuntime, info);
        } catch (Throwable throwable) {
            String failure = throwable.getMessage() == null ? throwable.toString() : throwable.getMessage();
            logger.log(Level.WARNING, "Failed to enable core " + info.version() + ", rolling back: " + failure, throwable);
            plugin.languageManager().reload(plugin.settings().language(), previous.jarPath());
            try {
                LoadedCore restored = loadAndEnable(previous.jarPath(), previous.info());
                current = restored;
                try {
                    Files.deleteIfExists(targetRuntime);
                } catch (IOException ignored) {
                }
                return SwapResult.failed("Hot-swap failed and rolled back to " + previous.version() + ": " + failure);
            } catch (Throwable rollbackError) {
                current = null;
                logger.log(Level.SEVERE, "CRITICAL: rollback failed after hot-swap error", rollbackError);
                return SwapResult.failed("Hot-swap failed and rollback failed. Update error: " + failure
                        + " / Rollback error: " + rollbackError.getMessage());
            }
        }

        current = replacement;
        plugin.languageManager().reload(plugin.settings().language(), targetRuntime);
        boolean mainJarInstalled = plugin.installMainJar(downloadedJar);
        cleanupRuntimeJars(targetRuntime);
        String message = "Core hot-swapped from " + previous.version() + " to " + info.version()
                + (mainJarInstalled ? "." : " (plugin jar replacement deferred to next restart).");
        logger.info(message);
        return SwapResult.applied(message);
    }

    private LoadedCore loadAndEnable(Path jarPath, JarInfo info) throws Exception {
        CoreClassLoader classLoader = new CoreClassLoader(jarPath, plugin.getClass().getClassLoader());
        CoreContextImpl context = new CoreContextImpl(plugin, host);
        try {
            Class<?> rawType = Class.forName(CoreApi.CORE_CLASS, true, classLoader);
            if (!MinevancedCore.class.isAssignableFrom(rawType)) {
                throw new IllegalStateException(CoreApi.CORE_CLASS + " does not implement MinevancedCore");
            }
            Constructor<?> constructor = rawType.getDeclaredConstructor();
            constructor.setAccessible(true);
            MinevancedCore core = (MinevancedCore) constructor.newInstance();
            core.enable(context);
            return new LoadedCore(classLoader, core, context, jarPath, info);
        } catch (Throwable throwable) {
            context.deactivate();
            try {
                classLoader.close();
            } catch (IOException ignored) {
            }
            if (throwable instanceof Exception exception) {
                throw exception;
            }
            throw new IllegalStateException("Could not initialize core " + info.version(), throwable);
        }
    }

    private void deactivate(LoadedCore loaded) {
        loaded.context().deactivate();
        try {
            loaded.core().disable();
        } catch (Throwable throwable) {
            logger.log(Level.WARNING, "Error while disabling core " + loaded.version(), throwable);
        }
        try {
            loaded.classLoader().close();
        } catch (IOException exception) {
            logger.log(Level.FINE, "Could not close core classloader", exception);
        }
    }

    private Path runtimeJar(JarInfo info) {
        return runtimeDirectory.resolve("Minevanced-" + info.version() + ".jar");
    }

    private void cleanupRuntimeJars(Path keep) {
        try (Stream<Path> files = Files.list(runtimeDirectory)) {
            List<Path> jars = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .sorted(Comparator.comparingLong((Path path) -> path.toFile().lastModified()).reversed())
                    .toList();
            Set<Path> retained = new HashSet<>();
            Path normalizedKeep = keep.toAbsolutePath().normalize();
            retained.add(normalizedKeep);
            for (Path jar : jars) {
                if (retained.size() >= KEEP_RUNTIME_JARS) {
                    break;
                }
                Path normalized = jar.toAbsolutePath().normalize();
                if (!retained.contains(normalized)) {
                    retained.add(normalized);
                }
            }
            for (Path jar : jars) {
                if (!retained.contains(jar.toAbsolutePath().normalize())) {
                    try {
                        Files.deleteIfExists(jar);
                    } catch (IOException exception) {
                        logger.log(Level.FINE, "Could not delete old runtime jar " + jar.getFileName(), exception);
                    }
                }
            }
        } catch (IOException exception) {
            logger.log(Level.FINE, "Could not clean runtime directory", exception);
        }
    }

    private record Candidate(Path path, JarInfo info) {
    }
}
