package dev.esteladac.minevanced.plugin.core;

import dev.esteladac.minevanced.api.CoreContext;
import dev.esteladac.minevanced.api.CoreHost;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

/**
 * Per-generation context that tracks listeners and scheduled tasks and gates
 * all callbacks with an active flag.
 */
final class CoreContextImpl implements CoreContext {
    private final MinevancedPlugin plugin;
    private final CoreHost host;
    private final Logger logger;
    private final AtomicBoolean active = new AtomicBoolean(true);
    private final Set<Listener> listeners = ConcurrentHashMap.newKeySet();
    private final Set<ScheduledTask> tasks = ConcurrentHashMap.newKeySet();

    CoreContextImpl(MinevancedPlugin plugin, CoreHost host) {
        this.plugin = plugin;
        this.host = host;
        this.logger = plugin.getLogger();
    }

    @Override
    public boolean isActive() {
        return active.get();
    }

    @Override
    public Logger logger() {
        return logger;
    }

    @Override
    public CoreHost host() {
        return host;
    }

    @Override
    public void registerListener(Listener listener) {
        Objects.requireNonNull(listener, "listener");
        if (!active.get()) {
            throw new IllegalStateException("Core context is no longer active");
        }
        listeners.add(listener);
        try {
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        } catch (RuntimeException exception) {
            listeners.remove(listener);
            throw exception;
        }
    }

    @Override
    public ScheduledTask runGlobal(Runnable task) {
        if (!canSchedule(task)) {
            return null;
        }
        try {
            ScheduledTask scheduled = plugin.getServer().getGlobalRegionScheduler().run(plugin, view -> {
                tasks.remove(view);
                execute(task);
            });
            track(scheduled);
            return scheduled;
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule global core task", exception);
            return null;
        }
    }

    @Override
    public ScheduledTask runGlobalLater(long delayTicks, Runnable task) {
        if (!canSchedule(task)) {
            return null;
        }
        try {
            ScheduledTask scheduled = plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, view -> {
                tasks.remove(view);
                execute(task);
            }, Math.max(1L, delayTicks));
            track(scheduled);
            return scheduled;
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule delayed global core task", exception);
            return null;
        }
    }

    @Override
    public ScheduledTask runGlobalAtFixedRate(long initialDelayTicks, long periodTicks, Runnable task) {
        if (!canSchedule(task)) {
            return null;
        }
        try {
            ScheduledTask scheduled = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(plugin,
                    view -> execute(task), Math.max(1L, initialDelayTicks), Math.max(1L, periodTicks));
            track(scheduled);
            return scheduled;
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule repeating global core task", exception);
            return null;
        }
    }

    @Override
    public ScheduledTask runAsync(Runnable task) {
        if (!canSchedule(task)) {
            return null;
        }
        try {
            ScheduledTask scheduled = plugin.getServer().getAsyncScheduler().runNow(plugin, view -> {
                tasks.remove(view);
                execute(task);
            });
            track(scheduled);
            return scheduled;
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule async core task", exception);
            return null;
        }
    }

    @Override
    public ScheduledTask runAsyncLater(long delay, TimeUnit unit, Runnable task) {
        if (!canSchedule(task) || unit == null) {
            return null;
        }
        try {
            ScheduledTask scheduled = plugin.getServer().getAsyncScheduler().runDelayed(plugin, view -> {
                tasks.remove(view);
                execute(task);
            }, Math.max(1L, delay), unit);
            track(scheduled);
            return scheduled;
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule delayed async core task", exception);
            return null;
        }
    }

    @Override
    public ScheduledTask runAsyncAtFixedRate(long initialDelay, long period, TimeUnit unit, Runnable task) {
        if (!canSchedule(task) || unit == null) {
            return null;
        }
        try {
            ScheduledTask scheduled = plugin.getServer().getAsyncScheduler().runAtFixedRate(plugin,
                    view -> execute(task), Math.max(1L, initialDelay), Math.max(1L, period), unit);
            track(scheduled);
            return scheduled;
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not schedule repeating async core task", exception);
            return null;
        }
    }

    private boolean canSchedule(Runnable task) {
        Objects.requireNonNull(task, "task");
        return active.get();
    }

    private void track(ScheduledTask scheduled) {
        if (scheduled != null) {
            tasks.add(scheduled);
        }
    }

    private void execute(Runnable task) {
        if (!active.get()) {
            return;
        }
        try {
            task.run();
        } catch (Throwable throwable) {
            logger.log(Level.WARNING, "Core task failed", throwable);
        }
    }

    /**
     * Stops all callbacks, unregisters listeners and cancels tracked tasks.
     */
    void deactivate() {
        if (!active.compareAndSet(true, false)) {
            return;
        }
        for (Listener listener : List.copyOf(listeners)) {
            try {
                HandlerList.unregisterAll(listener);
            } catch (Throwable throwable) {
                logger.log(Level.WARNING, "Could not unregister core listener", throwable);
            }
        }
        listeners.clear();

        for (ScheduledTask scheduled : List.copyOf(tasks)) {
            try {
                scheduled.cancel();
            } catch (Throwable throwable) {
                logger.log(Level.FINE, "Could not cancel core task", throwable);
            }
        }
        tasks.clear();
    }
}
