package dev.esteladac.minevanced.plugin.update;

import dev.esteladac.minevanced.api.CoreApi;
import dev.esteladac.minevanced.api.UpdateNotice;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.config.UpdaterSettings;
import dev.esteladac.minevanced.plugin.core.SwapResult;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Coordinates GitHub update checks, verified downloads and hot-swap application.
 */
public final class UpdateManager {
    private final MinevancedPlugin plugin;
    private final Logger logger;
    private final Path updatesDirectory;
    private final GitHubReleaseSource releaseSource;
    private final AtomicBoolean checkInProgress = new AtomicBoolean(false);

    private volatile UpdaterSettings updater;
    private volatile UpdateState state = UpdateState.empty();
    private volatile ScheduledTask startupTask;
    private volatile ScheduledTask periodicTask;
    private volatile boolean shuttingDown;

    public UpdateManager(MinevancedPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.updater = plugin.settings().updater();
        Path dataDirectory = plugin.getDataFolder().toPath();
        this.updatesDirectory = dataDirectory.resolve("updates");
        try {
            Files.createDirectories(updatesDirectory);
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Could not create updates directory: " + exception.getMessage(), exception);
        }
        this.releaseSource = new GitHubReleaseSource(dataDirectory.resolve("cache"), logger);
    }

    public void start() {
        this.updater = plugin.settings().updater();
        scheduleTasks(this.updater, true);
    }

    public void reconfigure(UpdaterSettings settings) {
        this.updater = settings;
        if (shuttingDown || !plugin.isEnabled()) {
            return;
        }
        try {
            plugin.getServer().getGlobalRegionScheduler().execute(plugin, () -> {
                if (!shuttingDown) {
                    scheduleTasks(this.updater, false);
                }
            });
        } catch (RuntimeException exception) {
            logger.log(Level.FINE, "Could not reschedule updater", exception);
        }
    }

    public void shutdown() {
        shuttingDown = true;
        cancelScheduledTasks();
    }

    public UpdateState state() {
        return state;
    }

    public Optional<UpdateNotice> notice() {
        UpdateState snapshot = state;
        if (snapshot.latestVersion() == null) {
            return Optional.empty();
        }
        try {
            Version latest = Version.parse(snapshot.latestVersion());
            Version current = Version.parse(plugin.coreManager().currentVersion());
            if (latest.compareTo(current) <= 0) {
                return Optional.empty();
            }
            return Optional.of(new UpdateNotice(current.toString(), latest.toString(), snapshot.restartRequired()));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    /**
     * Runs a check on Folia's async scheduler.
     *
     * @param download whether a newer release should be downloaded
     * @param apply whether a newer release should be applied
     * @param manual whether this was requested by an admin (works even if automatic checks are disabled)
     */
    public CompletableFuture<UpdateResult> checkAsync(boolean download, boolean apply, boolean manual) {
        if (!manual && !updater.enabled()) {
            return CompletableFuture.completedFuture(UpdateResult.disabled());
        }
        if (!checkInProgress.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(UpdateResult.busy());
        }

        CompletableFuture<UpdateResult> result = new CompletableFuture<>();
        try {
            plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
                if (shuttingDown) {
                    checkInProgress.set(false);
                    result.complete(UpdateResult.error("Plugin is disabling."));
                    return;
                }
                CompletableFuture<UpdateResult> operation;
                try {
                    operation = performCheck(download, apply, manual);
                } catch (Throwable throwable) {
                    operation = CompletableFuture.completedFuture(handleFailure(throwable));
                }
                operation.whenComplete((updateResult, error) -> {
                    UpdateResult finalResult;
                    if (error != null) {
                        finalResult = handleFailure(error);
                    } else if (updateResult != null) {
                        finalResult = updateResult;
                    } else {
                        finalResult = handleFailure(new IllegalStateException("Update operation returned no result."));
                    }
                    checkInProgress.set(false);
                    result.complete(finalResult);
                });
            });
        } catch (RuntimeException exception) {
            checkInProgress.set(false);
            result.complete(handleFailure(exception));
        }
        return result;
    }

    private CompletableFuture<UpdateResult> performCheck(boolean download, boolean apply, boolean manual)
            throws Exception {
        UpdaterSettings settings = this.updater;
        if (!manual && !settings.enabled()) {
            return CompletableFuture.completedFuture(UpdateResult.disabled());
        }
        if (!settings.hasValidRepository()) {
            throw new UpdateException("Invalid updater repository: " + settings.repository());
        }

        ReleaseInfo release = releaseSource.fetchLatest(settings);
        Version latest = release.version();
        Version current = Version.parse(plugin.coreManager().currentVersion());

        if (latest.compareTo(current) <= 0) {
            state = new UpdateState(latest.toString(), null, null, false, null);
            return CompletableFuture.completedFuture(UpdateResult.upToDate(current.toString()));
        }

        state = state.withLatest(latest.toString());
        UpdateState snapshot = state;
        if (apply && snapshot.restartRequired() && latest.toString().equals(snapshot.latestVersion())) {
            return CompletableFuture.completedFuture(UpdateResult.restartRequired(
                    current.toString(), latest.toString(), "Restart required to finish applying the previous update."));
        }

        if (!download) {
            return CompletableFuture.completedFuture(UpdateResult.available(current.toString(), latest.toString()));
        }

        Path jarPath = snapshot.downloadedJar();
        JarInfo jarInfo = null;
        if (jarPath != null && latest.toString().equals(snapshot.downloadedVersion()) && Files.isRegularFile(jarPath)) {
            try {
                jarInfo = JarValidator.readInfo(jarPath);
                if (!jarInfo.version().equals(latest)) {
                    jarPath = null;
                    jarInfo = null;
                }
            } catch (Exception exception) {
                logger.warning("Ignoring invalid downloaded update " + jarPath.getFileName() + ": "
                        + exception.getMessage());
                jarPath = null;
                jarInfo = null;
            }
        }

        if (jarPath == null) {
            jarPath = updatesDirectory.resolve(release.jarName());
            Path temporary = updatesDirectory.resolve(release.jarName() + ".part");
            try {
                Files.createDirectories(updatesDirectory);
                releaseSource.download(release, temporary);
                jarInfo = JarValidator.readInfo(temporary);
                if (!jarInfo.version().equals(latest)) {
                    throw new UpdateException("Downloaded jar version " + jarInfo.version()
                            + " does not match release " + latest + ".");
                }
                Files.move(temporary, jarPath, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception exception) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
                throw exception;
            }
            state = state.withDownloaded(latest.toString(), jarPath);
            snapshot = state;
        }
        if (jarInfo == null) {
            jarInfo = JarValidator.readInfo(jarPath);
        }

        if (!apply) {
            return CompletableFuture.completedFuture(UpdateResult.downloaded(current.toString(), latest.toString()));
        }
        if (shuttingDown) {
            throw new UpdateException("Plugin is disabling.");
        }

        if (jarInfo.coreApi() > CoreApi.VERSION) {
            boolean installed = plugin.installMainJar(jarPath);
            state = state.withRestartRequired(true);
            String detail = installed
                    ? "The plugin jar was replaced; restart the server to load the new bootstrap module."
                    : "The running plugin jar could not be replaced; replace it manually with " + jarPath;
            return CompletableFuture.completedFuture(
                    UpdateResult.restartRequired(current.toString(), latest.toString(), detail));
        }

        Path applyJar = jarPath;
        JarInfo applyInfo = jarInfo;
        return plugin.coreManager().hotSwap(applyJar, applyInfo).thenApply(swap -> {
            if (swap.outcome() == SwapResult.Outcome.APPLIED) {
                state = UpdateState.empty();
                try {
                    Files.deleteIfExists(applyJar);
                } catch (IOException ignored) {
                }
                return UpdateResult.applied(current.toString(), latest.toString(), swap.message());
            }
            if (swap.outcome() == SwapResult.Outcome.RESTART_REQUIRED) {
                plugin.installMainJar(applyJar);
                state = state.withRestartRequired(true);
                return UpdateResult.restartRequired(current.toString(), latest.toString(), swap.message());
            }
            state = state.withError(swap.message());
            return UpdateResult.error(swap.message());
        });
    }

    private UpdateResult handleFailure(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            message = error.toString();
        }
        if (error instanceof UpdateException) {
            logger.warning("Update failed: " + message);
        } else {
            logger.log(Level.WARNING, "Update failed: " + message, error);
        }
        UpdateState snapshot = state;
        state = new UpdateState(snapshot.latestVersion(), snapshot.downloadedVersion(), snapshot.downloadedJar(),
                snapshot.restartRequired(), message);
        return UpdateResult.error(message);
    }

    private void scheduleTasks(UpdaterSettings settings, boolean includeStartupCheck) {
        cancelScheduledTasks();
        if (shuttingDown || !plugin.isEnabled() || !settings.enabled()) {
            return;
        }

        if (includeStartupCheck && settings.checkOnStartup()) {
            long delayTicks = Math.max(1L, settings.initialDelaySeconds() * 20L);
            try {
                startupTask = plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task -> {
                    startupTask = null;
                    UpdaterSettings current = this.updater;
                    if (shuttingDown || !current.enabled()) {
                        return;
                    }
                    checkAsync(current.autoDownload(), current.autoApply(), false)
                            .whenComplete((result, error) -> logAutomaticResult(result, error));
                }, delayTicks);
            } catch (RuntimeException exception) {
                logger.log(Level.WARNING, "Could not schedule startup update check", exception);
            }
        }

        long periodTicks = Math.max(1L, settings.checkIntervalMinutes() * 60L * 20L);
        try {
            periodicTask = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(plugin, task -> {
                UpdaterSettings current = this.updater;
                if (shuttingDown || !current.enabled()) {
                    return;
                }
                checkAsync(current.autoDownload(), current.autoApply(), false)
                        .whenComplete((result, error) -> logAutomaticResult(result, error));
            }, periodTicks, periodTicks);
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule periodic update check", exception);
        }
    }

    private void cancelScheduledTasks() {
        ScheduledTask startup = startupTask;
        startupTask = null;
        if (startup != null) {
            try {
                startup.cancel();
            } catch (RuntimeException ignored) {
            }
        }
        ScheduledTask periodic = periodicTask;
        periodicTask = null;
        if (periodic != null) {
            try {
                periodic.cancel();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void logAutomaticResult(UpdateResult result, Throwable error) {
        if (error != null) {
            logger.log(Level.WARNING, "Automatic update task failed", error);
            return;
        }
        if (result == null) {
            return;
        }
        switch (result.status()) {
            case UPDATE_AVAILABLE -> logger.info("Minevanced update available: "
                    + result.currentVersion() + " -> " + result.latestVersion());
            case DOWNLOADED -> logger.info("Minevanced update " + result.latestVersion() + " downloaded.");
            case APPLIED -> logger.info("Minevanced hot-updated to " + result.latestVersion() + ".");
            case RESTART_REQUIRED -> logger.warning("Minevanced update " + result.latestVersion()
                    + " requires a server restart to finish applying.");
            case ERROR -> logger.warning("Minevanced update failed: " + result.detail());
            default -> {
            }
        }
    }
}
