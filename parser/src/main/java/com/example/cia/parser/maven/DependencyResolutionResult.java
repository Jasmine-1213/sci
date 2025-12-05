package com.example.cia.parser.maven;

import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Maven 依赖解析结果，包含 Jar 列表以及模块到依赖的映射关系。
 */
public final class DependencyResolutionResult {

    private final List<Path> jarFiles;
    private final Map<String, List<ResolvedDependency>> dependenciesByModule;

    public DependencyResolutionResult(final List<Path> jarFiles,
                                       final Map<String, List<ResolvedDependency>> dependenciesByModule) {
        this.jarFiles = Collections.unmodifiableList(jarFiles);
        this.dependenciesByModule = Collections.unmodifiableMap(new HashMap<>(dependenciesByModule));
    }

    public List<Path> getJarFiles() {
        return jarFiles;
    }

    public Map<String, List<ResolvedDependency>> getDependenciesByModule() {
        return dependenciesByModule;
    }

    public List<ResolvedDependency> getDependenciesForModule(final String moduleSelector) {
        return dependenciesByModule.getOrDefault(moduleSelector, Collections.emptyList());
    }
}
