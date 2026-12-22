package dev.esteladac.minevanced.api;

/**
 * Stable constants shared between the bootstrap plugin and the hot-swappable core.
 */
public final class CoreApi {
    /**
     * Version of the bootstrap/core contract. Must be incremented on breaking changes.
     */
    public static final int VERSION = 11;

    public static final String CORE_PACKAGE = "dev.esteladac.minevanced.core";
    public static final String CORE_CLASS = "dev.esteladac.minevanced.core.MinevancedCoreImpl";

    public static final String MANIFEST_PLUGIN = "Minevanced-Plugin";
    public static final String MANIFEST_VERSION = "Minevanced-Version";
    public static final String MANIFEST_CORE_API = "Minevanced-Core-Api";

    private CoreApi() {
    }
}
