package com.example.cia.parser.graph;

import com.example.cia.parser.model.ModuleComponentDependency;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarFile;

/**
 * Utility to resolve owning GAV and jar for a given external class FQN, with
 * caching.
 */
public final class BytecodeGavResolver {

    /**
     * 全局 Jar 级缓存在同一进程内随模块解析“单调增长”，跨模块共享；
     * 包→GAV、类→GAV 的决策缓存是“按模块独立”的，不会相互污染。
     */
    private static final Map<String, Map<String, String>> PACKAGE_GAV_INDEX_BY_MODULE = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> CLASS_GAV_CACHE_BY_MODULE = new ConcurrentHashMap<>();
    private static final Map<Path, Set<String>> JAR_ENTRY_CACHE = new ConcurrentHashMap<>();
    private static final Map<Path, Set<String>> PACKAGES_BY_JAR = new ConcurrentHashMap<>();

    private BytecodeGavResolver() {
    }

    public static String resolveGavForClassFqn(final String moduleName,
            final String classFqn,
            final List<ModuleComponentDependency> deps) {
                //TODO 性能优化，可以直接建立类与GAV的索引，而不是先按包索引再扫描jar
        if (classFqn == null || classFqn.isEmpty() || deps == null)
            return null;
        final String moduleKey = moduleName == null ? "__default__" : moduleName;
        final Map<String, String> classCache = CLASS_GAV_CACHE_BY_MODULE.computeIfAbsent(moduleKey,
                k -> new ConcurrentHashMap<>());
        final String cached = classCache.get(classFqn);
        if (cached != null)
            return cached;

        ensurePackageGavIndex(moduleKey, deps);
        final String pkg = packageOf(classFqn);
        if (!pkg.isEmpty()) {
            final String gav = PACKAGE_GAV_INDEX_BY_MODULE.getOrDefault(moduleKey, Collections.emptyMap()).get(pkg);
            if (gav != null && !gav.isEmpty()) {
                classCache.put(classFqn, gav);
                return gav;
            }
        }

        // fallback: scan jars to see who contains this class
        final List<ModuleComponentDependency> hits = new ArrayList<>();
        for (final ModuleComponentDependency d : deps) {
            final Path jar = d.getJarPath();
            if (jar == null)
                continue;
            try {
                if (jarContainsClass(jar, classFqn))
                    hits.add(d);
            } catch (IOException ignored) {
            }
        }
        if (hits.isEmpty())
            return null;
        ModuleComponentDependency chosen = null;
        for (final ModuleComponentDependency d : hits) {
            if (!d.isTransitive()) {
                chosen = d;
                break;
            }
        }
        if (chosen == null)
            chosen = hits.get(0);
        final String gav = nonEmpty(chosen.getResolvedGav(), chosen.getRequestedGav());
        if (gav != null && !gav.isEmpty())
            classCache.put(classFqn, gav);
        return gav;
    }

    public static Path findJarPathForGav(final List<ModuleComponentDependency> deps, final String gav) {
        if (gav == null || gav.isEmpty() || deps == null)
            return null;
        for (final ModuleComponentDependency d : deps) {
            final String rg = nonEmpty(d.getResolvedGav(), d.getRequestedGav());
            if (gav.equals(rg))
                return d.getJarPath();
        }
        return null;
    }

    public static boolean isGavAllowed(final String gav, final List<String> allowed, final List<String> denied) {
        if (gav == null || gav.isEmpty())
            return false;
        final String gid = parseGroupIdFromGav(gav);
        if (gid == null)
            return false;
        if (denied != null) {
            for (final String d : denied) {
                if (gid.startsWith(d))
                    return false;
            }
        }
        if (allowed == null || allowed.isEmpty())
            return true;
        for (final String a : allowed) {
            if (gid.startsWith(a))
                return true;
        }
        return false;
    }

    public static boolean isJdkClassFqn(final String classFqn) {
        if (classFqn == null)
            return false;
        return classFqn.startsWith("java.")
                || classFqn.startsWith("javax.")
                || classFqn.startsWith("jdk.")
                || classFqn.startsWith("sun.")
                || classFqn.startsWith("com.sun.")
                || classFqn.startsWith("org.w3c.")
                || classFqn.startsWith("org.xml.")
                || classFqn.startsWith("org.omg.")
                || classFqn.startsWith("org.ietf.");
    }

    private static void ensurePackageGavIndex(final String moduleKey, final List<ModuleComponentDependency> deps) {
        if (PACKAGE_GAV_INDEX_BY_MODULE.containsKey(moduleKey))
            return;
        final Map<String, String> index = new LinkedHashMap<>();
        for (final ModuleComponentDependency d : deps) {
            final Path jar = d.getJarPath();
            if (jar == null)
                continue;
            final String gav = nonEmpty(d.getResolvedGav(), d.getRequestedGav());
            if (gav == null || gav.isEmpty())
                continue;
            try {
                final Set<String> pkgs = extractPackagesFromJar(jar);
                for (final String p : pkgs)
                    index.putIfAbsent(p, gav);
            } catch (IOException ignored) {
            }
        }
        PACKAGE_GAV_INDEX_BY_MODULE.put(moduleKey, index);
    }

    private static Set<String> extractPackagesFromJar(final Path jarPath) throws IOException {
        if (jarPath == null)
            return java.util.Collections.emptySet();
        final Set<String> cached = PACKAGES_BY_JAR.get(jarPath);
        if (cached != null)
            return cached;
        final Set<String> names = loadJarEntryNames(jarPath);
        final Set<String> packages = new LinkedHashSet<>();
        for (final String name : names) {
            if (name == null || !name.endsWith(".class"))
                continue;
            if (name.contains("META-INF/"))
                continue;
            final int lastSlash = name.lastIndexOf('/');
            if (lastSlash > 0) {
                final String pkg = name.substring(0, lastSlash).replace('/', '.');
                if (!pkg.isEmpty())
                    packages.add(pkg);
            }
        }
        PACKAGES_BY_JAR.put(jarPath, packages);
        return packages;
    }

    private static boolean jarContainsClass(final Path jarPath, final String classFqn) throws IOException {
        final Set<String> names = loadJarEntryNames(jarPath);
        final String primary = classFqn.replace('.', '/') + ".class";
        if (names.contains(primary))
            return true;
        final int lastDot = classFqn.lastIndexOf('.');
        final String pkg = lastDot >= 0 ? classFqn.substring(0, lastDot) : "";
        final String cls = lastDot >= 0 ? classFqn.substring(lastDot + 1) : classFqn;
        final String alt = (pkg.isEmpty() ? "" : (pkg.replace('.', '/') + "/")) + cls.replace('.', '$') + ".class";
        return names.contains(alt);
    }

    private static Set<String> loadJarEntryNames(final Path jarPath) throws IOException {
        Set<String> cached = JAR_ENTRY_CACHE.get(jarPath);
        if (cached != null)
            return cached;
        final Set<String> names = new LinkedHashSet<>();
        try (JarFile jf = new JarFile(jarPath.toFile())) {
            final Enumeration<java.util.jar.JarEntry> it = jf.entries();
            while (it.hasMoreElements()) {
                final java.util.jar.JarEntry e = it.nextElement();
                final String name = e.getName();
                if (name != null)
                    names.add(name);
            }
        }
        JAR_ENTRY_CACHE.put(jarPath, names);
        return names;
    }

    private static String parseGroupIdFromGav(final String gav) {
        if (gav == null)
            return null;
        final int idx = gav.indexOf(':');
        return idx > 0 ? gav.substring(0, idx) : gav;
    }

    private static String nonEmpty(final String a, final String b) {
        return (a != null && !a.isEmpty()) ? a : ((b != null && !b.isEmpty()) ? b : null);
    }

    private static String packageOf(final String classFqn) {
        if (classFqn == null)
            return "";
        final int lastDot = classFqn.lastIndexOf('.');
        return lastDot > 0 ? classFqn.substring(0, lastDot) : "";
    }
}
