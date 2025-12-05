package com.example.cia.parser.project;

import java.nio.file.Path;
import java.util.Objects;

/**
 * 描述一个 Maven 模块或单体模块的关键信息。
 */
public final class ProjectModule {

    private final String name;
    private final Path moduleRoot;
    private final Path sourcePath;
    private final Path resourcesPath;
    private final ModuleCoordinates coordinates;

    public ProjectModule(final String name, final Path moduleRoot, final Path sourcePath, final Path resourcesPath,
                         final ModuleCoordinates coordinates) {
        this.name = Objects.requireNonNull(name, "name");
        this.moduleRoot = Objects.requireNonNull(moduleRoot, "moduleRoot");
        this.sourcePath = Objects.requireNonNull(sourcePath, "sourcePath");
        this.resourcesPath = resourcesPath;
        this.coordinates = coordinates;
    }

    public String getName() {
        return name;
    }

    public Path getModuleRoot() {
        return moduleRoot;
    }

    public Path getSourcePath() {
        return sourcePath;
    }

    public Path getResourcesPath() {
        return resourcesPath;
    }

    public ModuleCoordinates getCoordinates() {
        return coordinates;
    }
}
