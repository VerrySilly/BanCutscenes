package com.example.bancutscenes;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class CutsceneLoader {

    static final String PACKAGE = "com.example.bancutscenes.cutscenes";

    private CutsceneLoader() {
    }

    static List<Cutscene> discover(BanCutscenesPlugin plugin) {
        List<Cutscene> found = new ArrayList<>();
        String prefix = PACKAGE.replace('.', '/') + "/";
        File file = plugin.jarFile();

        try (JarFile jar = new JarFile(file)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.startsWith(prefix) || !name.endsWith(".class") || name.contains("$")) continue;
                String className = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                Cutscene cutscene = instantiate(plugin, className);
                if (cutscene != null) found.add(cutscene);
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not scan the plugin jar for cutscenes: " + ex);
        }

        found.sort(Comparator.comparingInt(Cutscene::order).thenComparing(Cutscene::id));
        return found;
    }

    private static Cutscene instantiate(BanCutscenesPlugin plugin, String className) {
        try {
            Class<?> type = Class.forName(className, true, plugin.getClass().getClassLoader());
            if (!Cutscene.class.isAssignableFrom(type)
                    || type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
                return null;
            }
            Constructor<?> constructor;
            try {
                constructor = type.getConstructor(BanCutscenesPlugin.class);
                return (Cutscene) constructor.newInstance(plugin);
            } catch (NoSuchMethodException ignored) {
                constructor = type.getConstructor();
                return (Cutscene) constructor.newInstance();
            }
        } catch (Exception | LinkageError ex) {
            plugin.getLogger().warning("Could not load cutscene " + className + ": " + ex);
            return null;
        }
    }
}
