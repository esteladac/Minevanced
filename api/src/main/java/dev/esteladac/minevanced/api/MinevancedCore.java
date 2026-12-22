package dev.esteladac.minevanced.api;

/**
 * Entry point implemented by the hot-swappable core.
 */
public interface MinevancedCore {
    /**
     * Called when this core generation is activated.
     */
    void enable(CoreContext context) throws Exception;

    /**
     * Called before this core generation is unloaded.
     */
    void disable();

    /**
     * Called by {@code /minevanced reload} without reloading classes.
     */
    default void reload() {
    }
}
