package dev.esteladac.minevanced.api;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.bukkit.event.Listener;

/**
 * Services exposed by the bootstrap to the active core generation.
 * All scheduling and listener registrations made through this context are
 * tracked and cleaned up automatically when the core is hot-swapped.
 */
public interface CoreContext {
    boolean isActive();

    Logger logger();

    CoreHost host();

    void registerListener(Listener listener);

    ScheduledTask runGlobal(Runnable task);

    ScheduledTask runGlobalLater(long delayTicks, Runnable task);

    ScheduledTask runGlobalAtFixedRate(long initialDelayTicks, long periodTicks, Runnable task);

    ScheduledTask runAsync(Runnable task);

    ScheduledTask runAsyncLater(long delay, TimeUnit unit, Runnable task);

    ScheduledTask runAsyncAtFixedRate(long initialDelay, long period, TimeUnit unit, Runnable task);
}
