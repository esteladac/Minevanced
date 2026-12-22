package dev.esteladac.minevanced.plugin.core;

import dev.esteladac.minevanced.api.CoreApi;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;

/**
 * Loads core classes child-first from the runtime jar so an updated core never
 * mixes with classes from the bootstrap's own jar. Everything outside the core
 * package (API, Folia, Adventure...) is delegated to the parent loader.
 */
public final class CoreClassLoader extends URLClassLoader {
    private static final String CORE_PREFIX = CoreApi.CORE_PACKAGE + ".";

    public CoreClassLoader(Path jar, ClassLoader parent) throws MalformedURLException {
        super(new URL[] {jar.toUri().toURL()}, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith(CORE_PREFIX)) {
            return super.loadClass(name, resolve);
        }
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null) {
                type = findClass(name);
            }
            if (resolve) {
                resolveClass(type);
            }
            return type;
        }
    }
}
