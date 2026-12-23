package com.mythicpowers.boot;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.classloader.ConfiguredPluginClassLoader;
import io.papermc.paper.plugin.provider.classloader.PluginClassLoaderGroup;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;

/**
 * Starts a test the way a server starts a plugin: the plugin's classes (and the tests) come out of a class loader of their own.
 * Boot <folders with classes and resources, with : between them> <test> <its arguments>
 */
public final class Boot extends URLClassLoader implements ConfiguredPluginClassLoader {

    private JavaPlugin plugin;

    private Boot(URL[] from) {
        super(from, Boot.class.getClassLoader());
    }

    @Override public PluginMeta getConfiguration() { return null; }
    @Override public Class<?> loadClass(String name, boolean resolve, boolean global, boolean libraries) throws ClassNotFoundException { return loadClass(name, resolve); }
    @Override public void init(JavaPlugin plugin) { this.plugin = plugin; }
    @Override public JavaPlugin getPlugin() { return plugin; }
    @Override public PluginClassLoaderGroup getGroup() { return null; }

    public static void main(String[] args) throws Exception {
        String[] parts = args[0].split(File.pathSeparator);
        URL[] from = new URL[parts.length];
        for (int i = 0; i < parts.length; i++) from[i] = new File(parts[i]).toURI().toURL();
        Boot boot = new Boot(from);
        Thread.currentThread().setContextClassLoader(boot);
        boot.loadClass(args[1]).getMethod("main", String[].class).invoke(null, (Object) Arrays.copyOfRange(args, 2, args.length));
    }
}
