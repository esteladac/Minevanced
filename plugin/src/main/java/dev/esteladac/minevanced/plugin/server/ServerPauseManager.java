package dev.esteladac.minevanced.plugin.server;

import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.config.PauseSettings;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Server;
import org.bukkit.ServerTickManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Pauses world simulation while no players are connected and resumes as soon
 * as a connection arrives.
 *
 * <p>Folia disables Paper's pause-when-empty and the vanilla tick-freeze loop,
 * so this manager uses {@link ServerTickManager#setFrozen(boolean)} and also
 * calls the server tick-rate manager's {@code tick()} method (skipped by Folia)
 * so {@code runGameElements} flips to false and region ticking skips world
 * simulation. Global scheduler tasks/network/console keep running.</p>
 */
public final class ServerPauseManager implements Listener {
    private final MinevancedPlugin plugin;
    private final Logger logger;

    private volatile boolean enabled;
    private volatile int delaySeconds = 1;
    private volatile long emptySinceNanos;
    private volatile boolean pausedByPlugin;
    private volatile boolean reflectionFailed;
    private volatile boolean listenerRegistered;
    private ScheduledTask checkTask;
    private Object nmsTickRateManager;
    private Method tickRateManagerTick;
    private boolean pauseLogged;

    public ServerPauseManager(MinevancedPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    public synchronized void registerListener() {
        if (listenerRegistered) {
            return;
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        listenerRegistered = true;
    }

    public synchronized void apply(PauseSettings settings) {
        boolean wasEnabled = enabled;
        enabled = settings.enabled();
        delaySeconds = Math.max(1, settings.delaySeconds());
        reflectionFailed = false;
        pauseLogged = false;

        if (!enabled) {
            cancelTask();
            if (pausedByPlugin) {
                resume("pause-when-empty disabled");
            }
            emptySinceNanos = 0;
            return;
        }

        if (!wasEnabled || checkTask == null) {
            emptySinceNanos = 0;
            scheduleCheckTask();
        }
        if (pausedByPlugin) {
            return;
        }
        if (plugin.getServer().getOnlinePlayers().isEmpty() && emptySinceNanos == 0) {
            emptySinceNanos = System.nanoTime();
        }
        logger.info("Pause when empty enabled: the server will pause after " + delaySeconds
                + " second(s) without players and resume when a player connects.");
    }

    public synchronized void shutdown() {
        cancelTask();
        if (pausedByPlugin) {
            resume("plugin disable");
        }
        if (listenerRegistered) {
            HandlerList.unregisterAll(this);
            listenerRegistered = false;
        }
    }

    public boolean isPaused() {
        try {
            return plugin.getServer().getServerTickManager().isFrozen();
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public boolean isPausedByPlugin() {
        return pausedByPlugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        onPlayerConnecting();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        onPlayerConnecting();
    }

    void onPlayerConnecting() {
        if (!pausedByPlugin) {
            emptySinceNanos = 0;
            return;
        }
        emptySinceNanos = 0;
        try {
            plugin.getServer().getGlobalRegionScheduler().execute(plugin, () -> {
                synchronized (this) {
                    if (pausedByPlugin) {
                        resume("player connection");
                    }
                }
            });
        } catch (RuntimeException exception) {
            synchronized (this) {
                if (pausedByPlugin) {
                    resume("player connection");
                }
            }
        }
    }

    private synchronized void scheduleCheckTask() {
        cancelTask();
        if (!enabled || !plugin.isEnabled()) {
            return;
        }
        try {
            checkTask = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(
                    plugin, task -> checkEmpty(), 20L, 20L);
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule the pause-when-empty check task", exception);
        }
    }

    private synchronized void cancelTask() {
        ScheduledTask task = checkTask;
        checkTask = null;
        if (task != null) {
            try {
                task.cancel();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private synchronized void checkEmpty() {
        if (!enabled || reflectionFailed || !plugin.isEnabled()) {
            return;
        }
        Server server = plugin.getServer();
        if (!server.getOnlinePlayers().isEmpty()) {
            emptySinceNanos = 0;
            if (pausedByPlugin) {
                resume("player online");
            }
            return;
        }
        if (pausedByPlugin) {
            return;
        }
        long now = System.nanoTime();
        if (emptySinceNanos == 0) {
            emptySinceNanos = now;
            return;
        }
        long elapsed = now - emptySinceNanos;
        if (elapsed < TimeUnit.SECONDS.toNanos(delaySeconds)) {
            return;
        }
        if (server.getServerTickManager().isFrozen()) {
            return;
        }
        if (!applyFrozenState(true)) {
            reflectionFailed = true;
            logger.warning("Pause when empty disabled: could not update Folia's tick freeze state.");
            return;
        }
        pausedByPlugin = true;
        if (!pauseLogged) {
            pauseLogged = true;
            logger.info("Server paused: no players connected (world simulation frozen).");
        }
    }

    private void resume(String reason) {
        if (!applyFrozenState(false)) {
            logger.severe("Could not resume the server from pause-when-empty (" + reason + ").");
            return;
        }
        pausedByPlugin = false;
        emptySinceNanos = 0;
        logger.info("Server resumed (" + reason + ").");
    }

    private boolean applyFrozenState(boolean frozen) {
        try {
            Object manager = resolveTickRateManager();
            ServerTickManager tickManager = plugin.getServer().getServerTickManager();
            tickManager.setFrozen(frozen);
            // Folia removed tickRateManager.tick() from its region loop; invoke it
            // so runGameElements follows the frozen flag and world simulation stops.
            tickRateManagerTick.invoke(manager);
            return true;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            logger.log(Level.WARNING, "Could not apply Folia tick freeze state (" + frozen + ")", exception);
            return false;
        }
    }

    private Object resolveTickRateManager() throws ReflectiveOperationException {
        if (nmsTickRateManager != null && tickRateManagerTick != null) {
            return nmsTickRateManager;
        }
        Object craftServer = plugin.getServer();
        Method getServer = craftServer.getClass().getMethod("getServer");
        Object nmsServer = getServer.invoke(craftServer);
        Method getTickRateManager = nmsServer.getClass().getMethod("tickRateManager");
        Object manager = getTickRateManager.invoke(nmsServer);
        Method tick = manager.getClass().getMethod("tick");
        tick.setAccessible(true);
        this.nmsTickRateManager = manager;
        this.tickRateManagerTick = tick;
        return manager;
    }
}
