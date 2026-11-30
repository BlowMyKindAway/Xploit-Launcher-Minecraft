package net.xploitlauncher.bootstrap.launcher;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Enumeration;

public class ChildFirstClassloader extends URLClassLoader {
    private static final String SLF4J_PROVIDER_SERVICE =
            "META-INF/services/org.slf4j.spi.SLF4JServiceProvider";

    static {
        registerAsParallelCapable();
    }

    private final ClassLoader system;

    public ChildFirstClassloader(URL[] urls, ClassLoader parent) {
        super(urls, parent);
        system = getSystemClassLoader();
    }
    
    // The launcher ships its own SLF4J provider (log4j) in its libraries. If this
    // service lookup is delegated to the bootstrap classloader as well, SLF4J finds
    // providers implementing another SLF4JServiceProvider and logs "not a subtype".
    @Override
    public Enumeration<URL> getResources(String name) throws IOException {
        if (SLF4J_PROVIDER_SERVICE.equals(name)) {
            return findResources(name);
        }
        return super.getResources(name);
    }

    @Override
    public URL getResource(String name) {
        if (SLF4J_PROVIDER_SERVICE.equals(name)) {
            return findResource(name);
        }
        return super.getResource(name);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> loadedClass = findLoadedClass(name);
            if (loadedClass == null) {
                try {
                    loadedClass = findClass(name);
                } catch (ClassNotFoundException e) {
                    try {
                        loadedClass = super.loadClass(name, resolve);
                    } catch (ClassNotFoundException e1) {
                        try {
                            loadedClass = system.loadClass(name);
                        } catch (ClassNotFoundException e2) {
                            e.addSuppressed(e1);
                            e.addSuppressed(e2);
                            throw e;
                        }
                    }
                }
            }

            if (resolve) {
                resolveClass(loadedClass);
            }

            return loadedClass;
        }
    }
}
