package dev.esteladac.minevanced.plugin.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.esteladac.minevanced.api.CoreApi;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CoreClassLoaderTest {
    @TempDir
    Path tempDir;

    @Test
    void loadsCorePackageChildFirstAndDelegatesApiToParent() throws Exception {
        String entryName = "dev/esteladac/minevanced/core/ClassLoaderFixture.class";
        Path jar = tempDir.resolve("fixture.jar");
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(entryName);
             OutputStream output = Files.newOutputStream(jar);
             JarOutputStream jarOutput = new JarOutputStream(output)) {
            if (input == null) {
                throw new IllegalStateException("Missing test fixture class bytes");
            }
            jarOutput.putNextEntry(new JarEntry(entryName));
            input.transferTo(jarOutput);
            jarOutput.closeEntry();
        }

        ClassLoader parent = getClass().getClassLoader();
        try (CoreClassLoader loader = new CoreClassLoader(jar, parent)) {
            Class<?> childType = loader.loadClass("dev.esteladac.minevanced.core.ClassLoaderFixture");
            Class<?> parentType = parent.loadClass("dev.esteladac.minevanced.core.ClassLoaderFixture");
            assertNotSame(parentType, childType);
            assertSame(parentType.getClassLoader(), parent);
            Method marker = childType.getMethod("marker");
            assertEquals("parent", marker.invoke(null));

            assertSame(CoreApi.class, loader.loadClass(CoreApi.class.getName()));
        }
    }
}
