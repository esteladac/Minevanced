package dev.esteladac.minevanced.core;

import dev.esteladac.minevanced.api.CoreContext;
import dev.esteladac.minevanced.api.MinevancedCore;
import dev.esteladac.minevanced.core.listener.UpdateNotifyListener;

/**
 * Base implementation of the hot-swappable core.
 */
public final class MinevancedCoreImpl implements MinevancedCore {
    private CoreContext context;

    @Override
    public void enable(CoreContext context) {
        this.context = context;
        context.registerListener(new UpdateNotifyListener(context.host()));
        context.logger().info("Minevanced core enabled.");
    }

    @Override
    public void disable() {
        context.logger().info("Minevanced core disabled.");
        context = null;
    }

    @Override
    public void reload() {
        if (context != null) {
            context.logger().info("Minevanced core reloaded.");
        }
    }
}
