package dev.esteladac.minevanced.plugin.core;

import dev.esteladac.minevanced.api.MinevancedCore;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.update.JarInfo;
import java.nio.file.Path;

final class LoadedCore {
    private final CoreClassLoader classLoader;
    private final MinevancedCore core;
    private final CoreContextImpl context;
    private final Path jarPath;
    private final JarInfo info;

    LoadedCore(CoreClassLoader classLoader, dev.esteladac.minevanced.api.MinevancedCore core,
               CoreContextImpl context, Path jarPath, JarInfo info) {
        this.classLoader = classLoader;
        this.core = core;
        this.context = context;
        this.jarPath = jarPath;
        this.info = info;
    }

    CoreClassLoader classLoader() {
        return classLoader;
    }

    dev.esteladac.minevanced.api.MinevancedCore core() {
        return core;
    }

    CoreContextImpl context() {
        return context;
    }

    Path jarPath() {
        return jarPath;
    }

    JarInfo info() {
        return info;
    }

    String version() {
        return info.version().toString();
    }
}
