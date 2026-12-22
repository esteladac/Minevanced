package dev.esteladac.minevanced.core;

/**
 * Test-only fixture whose class bytes are packaged into a child jar to verify
 * child-first loading.
 */
public final class ClassLoaderFixture {
    private ClassLoaderFixture() {
    }

    public static String marker() {
        return "parent";
    }
}
