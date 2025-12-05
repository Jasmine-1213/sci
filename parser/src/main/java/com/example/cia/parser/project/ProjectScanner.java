package com.example.cia.parser.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于目录结构推断待解析的模块列表。
 */
public class ProjectScanner {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectScanner.class);

    /**
     * 扫描指定根目录，自动识别包含 src/main/java 的模块。
     *
     * @param projectRoot 工程根目录
     * @param includes    指定需要解析的模块名称，空表示全部
     * @return 模块列表
     */
    public List<ProjectModule> scanModules(final Path projectRoot, final List<String> includes) {
        final Set<String> includeSet = new HashSet<>();
        if (includes != null) {
            includes.stream().filter(item -> item != null && !item.isEmpty()).forEach(includeSet::add);
        }
        final List<ProjectModule> modules = new ArrayList<>();

        // 先检查根目录自身是否是模块
        final Path rootJava = projectRoot.resolve("src/main/java");
        if (Files.isDirectory(rootJava) && match(includeSet, projectRoot.getFileName().toString())) {
            modules.add(buildModule(projectRoot));
        }

        try (Stream<Path> stream = Files.list(projectRoot)) {
            stream.filter(Files::isDirectory)
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .forEach(path -> {
                    final Path javaPath = path.resolve("src/main/java");
                    if (Files.isDirectory(javaPath) && match(includeSet, path.getFileName().toString())) {
                        modules.add(buildModule(path));
                    }
                });
        } catch (IOException ioException) {
            LOGGER.warn("扫描模块目录失败：{}", projectRoot, ioException);
        }

        LOGGER.info("识别到 {} 个模块", modules.size());
        modules.forEach(module -> LOGGER.info("模块：{} -> {}", module.getName(), module.getSourcePath()));
        return modules;
    }

    private boolean match(final Set<String> includeSet, final String name) {
        return includeSet.isEmpty() || includeSet.contains(name);
    }

    private ProjectModule buildModule(final Path moduleRoot) {
        final Path sourcePath = moduleRoot.resolve("src/main/java");
        final Path resourcesPath = moduleRoot.resolve("src/main/resources");
        final ModuleCoordinates coordinates = ModulePomParser.parseCoordinates(moduleRoot.resolve("pom.xml"));
        return new ProjectModule(moduleRoot.getFileName().toString(), moduleRoot, sourcePath,
            Files.isDirectory(resourcesPath) ? resourcesPath : null, coordinates);
    }
}
