package com.example.cia.parser.maven;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.InvalidPathException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 调用 Maven dependency:list 获取外部 Jar，并结合 dependency:tree 识别版本仲裁与冲突。
 */
public class MavenDependencyResolver {
    private final Path localRepo;

    public MavenDependencyResolver() {
        Path repo = null;
        try {
            final String sys = System.getProperty("cia.maven.repo.local");
            final String env = System.getenv("CIA_M2");
            if (sys != null && !sys.trim().isEmpty()) {
                repo = java.nio.file.Paths.get(sys.trim());
            } else if (env != null && !env.trim().isEmpty()) {
                repo = java.nio.file.Paths.get(env.trim());
            } else {
                // 未配置时，使用 Maven 默认本地仓库（不覆盖 -Dmaven.repo.local）
                repo = null;
            }
            if (repo != null) {
                java.nio.file.Files.createDirectories(repo);
            }
        } catch (Exception ignored) {
            // 出错时也回退到默认本地仓库
            repo = null;
        }
        this.localRepo = repo;
        if (this.localRepo != null) {
            LOGGER.info("使用隔离的本地仓库: {}", this.localRepo.toAbsolutePath());
        } else {
            LOGGER.info("使用默认本地仓库 (~/.m2/repository)");
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(MavenDependencyResolver.class);
    private static final Pattern LINE_WITH_CLASSIFIER = Pattern.compile(
            "^([^:]+):([^:]+):([^:]+):([^:]+):([^:]+):([^:]+):(.*)$");
    private static final Pattern LINE_WITHOUT_CLASSIFIER = Pattern.compile(
            "^([^:]+):([^:]+):([^:]+):([^:]+):([^:]+):(.*)$");

    /**
     * 解析依赖，支持排除内部模块（artifactId/groupId）。
     */
    public DependencyResolutionResult resolveDependencies(final Path projectRoot,
            final List<String> moduleSelectors,
            final List<String> excludeArtifactIds,
            final List<String> excludeGroupIds) {
        final Path pomPath = projectRoot.resolve("pom.xml");
        if (!Files.isRegularFile(pomPath)) {
            throw new IllegalStateException("指定目录下未找到 pom.xml: " + pomPath);
        }
        final Set<Path> jars = new LinkedHashSet<>();
        final Map<String, List<ResolvedDependency>> dependenciesByModule = new HashMap<>();
        final List<String> targets = new ArrayList<>();
        if (moduleSelectors == null || moduleSelectors.isEmpty()) {
            targets.add(null);
        } else {
            targets.addAll(moduleSelectors);
        }
        for (final String selector : targets) {
            final String normalizedKey = selector == null ? "" : selector;
            try {
                final List<ResolvedDependency> dependencies = collectModuleDependencies(projectRoot, pomPath, selector,
                        excludeArtifactIds, excludeGroupIds);
                dependenciesByModule.put(normalizedKey, dependencies);
                dependencies.stream()
                        .map(ResolvedDependency::getFilePath)
                        .filter(path -> path != null && Files.isRegularFile(path))
                        .forEach(jars::add);
                LOGGER.info("模块 {} 识别到外部依赖 {} 个", normalizedKey.isEmpty() ? "root" : normalizedKey,
                        dependencies.size());
            } catch (IllegalStateException exception) {
                final String name = normalizedKey.isEmpty() ? "root" : normalizedKey;
                LOGGER.warn("模块 {} 依赖解析失败: {}", name, exception.getMessage());
            }
        }
        LOGGER.info("合计识别外部 Jar {} 个", jars.size());
        return new DependencyResolutionResult(new ArrayList<>(jars), dependenciesByModule);
    }

    private List<ResolvedDependency> collectModuleDependencies(final Path workDir, final Path pomPath,
            final String moduleSelector, final List<String> excludeArtifactIds, final List<String> excludeGroupIds) {
        final String label = moduleSelector == null || moduleSelector.isEmpty() ? "root" : moduleSelector;
        try {
            final Path outputFile = Files.createTempFile("cia-deps", ".txt");
            final Path treeFile = Files.createTempFile("cia-deps-tree", ".txt");
            try {
                runMavenDependencyList(workDir, pomPath, moduleSelector, outputFile, excludeArtifactIds,
                        excludeGroupIds);
                final List<ResolvedDependency> moduleDeps = parseDependencyFile(outputFile,
                        workDir.toAbsolutePath().getRoot());

                // 解析 dependency:tree，补充仲裁（冲突）及直/传递标记
                try {
                    runMavenDependencyTree(workDir, pomPath, moduleSelector, treeFile, excludeArtifactIds,
                            excludeGroupIds);
                    final TreeMediation mediation = parseDependencyTreeFile(treeFile);
                    final List<ResolvedDependency> enriched = enrichWithMediation(moduleDeps, mediation);
                    LOGGER.info("模块 {} 解析依赖 {} 条", label, enriched.size());
                    return enriched;
                } catch (IOException ioe) {
                    LOGGER.warn("模块 {} 解析 dependency:tree 失败，回退使用 dependency:list 结果: {}", label, ioe.getMessage());
                    LOGGER.info("模块 {} 解析依赖 {} 条", label, moduleDeps.size());
                    return moduleDeps;
                }
            } finally {
                Files.deleteIfExists(outputFile);
                Files.deleteIfExists(treeFile);
            }
        } catch (IOException ioException) {
            throw new IllegalStateException("执行 Maven dependency:list 失败", ioException);
        }
    }

    private void runMavenDependencyList(final Path workDir, final Path pomPath, final String moduleSelector,
            final Path outputFile, final List<String> excludeArtifactIds, final List<String> excludeGroupIds)
            throws IOException {
        // Prefer excluding reactor to only list true external JARs
        List<String> command = buildListCommand(pomPath, moduleSelector, outputFile, true, excludeArtifactIds,
                excludeGroupIds);
        LOGGER.info("执行 Maven 命令: {}", String.join(" ", command));
        int exit = execMaven(workDir, command);
        if (exit != 0) {
            throw new IllegalStateException("Maven 命令执行失败，退出码:" + exit);
        }
    }

    private int execMaven(final Path workDir, final List<String> command) throws IOException {
        final ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        final Process process = builder.start();
        final StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
                LOGGER.debug(line);
            }
        }
        final int exit = waitFor(process);
        if (exit != 0) {
            LOGGER.error("Maven 命令执行失败，输出如下:\n{}", output);
        }
        return exit;
    }

    private int waitFor(final Process process) {
        try {
            return process.waitFor();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            return -1;
        }
    }

    private List<String> buildListCommand(final Path pomPath, final String moduleSelector, final Path outputFile,
            final boolean excludeReactor, final List<String> excludeArtifactIds, final List<String> excludeGroupIds) {
        final List<String> base = new ArrayList<>();
        if (isWindows()) {
            base.add("cmd.exe");
            base.add("/c");
            base.add("mvn");
        } else {
            base.add("mvn");
        }
        base.add("-f");
        base.add(pomPath.toAbsolutePath().toString());
        if (moduleSelector != null && !moduleSelector.isEmpty()) {
            base.add("-pl");
            base.add(moduleSelector);
            base.add("-am");
        }
        base.add("-U");
        base.add("compile");
        base.add("dependency:list");
        base.add("-DincludeTypes=jar");
        base.add("-DincludeScope=compile");
        final String outputArg = "-DoutputFile=" + outputFile.toAbsolutePath();
        base.add(outputArg);
        base.add("-DappendOutput=false");
        base.add("-DoutputAbsoluteArtifactFilename=true");
        base.add("-Dmdep.failOnWarning=false");
        base.add("-Dmdep.excludeReactor=" + String.valueOf(excludeReactor));
        base.add("-Dmdep.ignoreMissingArtifact=false");
        if (excludeArtifactIds != null && !excludeArtifactIds.isEmpty()) {
            base.add("-DexcludeArtifactIds=" + String.join(",", excludeArtifactIds));
        }
        base.add("-DskipTests");
        if (localRepo != null) {
            base.add("-Dmaven.repo.local=" + localRepo.toAbsolutePath());
        }
        return base;
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ENGLISH).contains("win");
    }

    private List<ResolvedDependency> parseDependencyFile(final Path outputFile, final Path defaultRoot)
            throws IOException {

        final Map<String, ResolvedDependency.Builder> builderByKey = new LinkedHashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(outputFile)) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                final ParsedDependency parsed = parseDependencyLine(line);
                if (parsed == null) {
                    continue;
                }
                final Path jarPath = resolveJarPath(parsed.getFilePath(), defaultRoot);
                final String identity = dependencyIdentity(parsed.getGroupId(), parsed.getArtifactId(),
                        parsed.getVersion(), parsed.getScope(), parsed.getClassifier());
                final ResolvedDependency.Builder builder = builderByKey.computeIfAbsent(identity,
                        key -> ResolvedDependency.builder(parsed.getGroupId(), parsed.getArtifactId())
                                .requestedVersion(parsed.getVersion())
                                .resolvedVersion(parsed.getVersion())
                                .scope(parsed.getScope())
                                .classifier(parsed.getClassifier()));
                if (jarPath != null) {
                    builder.jarPath(jarPath);
                }
            }
        }
        return builderByKey.values().stream()
                .map(ResolvedDependency.Builder::build)
                .collect(Collectors.toList());
    }

    private String dependencyIdentity(final String groupId, final String artifactId,
            final String version, final String scope, final String classifier) {
        return groupId + ":" + artifactId + ":" + (version == null ? "" : version) + ":" +
                (scope == null ? "" : scope) + ":" + (classifier == null ? "" : classifier);
    }

    private Path resolveJarPath(final String filePath, final Path defaultRoot) {
        if (filePath == null || filePath.isEmpty()) {
            return null;
        }
        Path jarPath = toPathQuietly(filePath);
        if (jarPath != null && Files.isRegularFile(jarPath)) {
            return jarPath;
        }
        final String normalized = filePath.replaceFirst("^[\\\\/]+", "");
        if (defaultRoot != null && !normalized.isEmpty()) {
            Path root = defaultRoot;
            if (root.getRoot() != null) {
                root = root.getRoot();
            }
            final Path candidate = root.resolve(normalized);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        final String systemDrive = System.getenv("SystemDrive");
        if (systemDrive != null && !systemDrive.isEmpty() && !normalized.isEmpty()) {
            final Path candidate = toPathQuietly(systemDrive + "\\" + normalized);
            if (candidate != null && Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return jarPath;
    }

    private Path toPathQuietly(final String pathValue) {
        try {
            return Paths.get(pathValue);
        } catch (InvalidPathException invalidPathException) {
            LOGGER.debug("非法路径: {}", pathValue, invalidPathException);
            return null;
        }
    }

    private ParsedDependency parseDependencyLine(final String line) {
        // Windows 路径盘符含冒号，如 C:\\，优先按 scope 规则解析 6/7 段，再回退正则。
        final java.util.function.Predicate<String> isScope = s -> {
            if (s == null)
                return false;
            final String v = s.toLowerCase(Locale.ENGLISH).trim();
            return v.equals("compile") || v.equals("provided") || v.equals("runtime")
                    || v.equals("test") || v.equals("system") || v.equals("import");
        };

        // 无 classifier：groupId:artifactId:type:version:scope:filePath
        final String[] p6 = line.split(":", 6);
        if (p6.length == 6 && isScope.test(p6[4])) {
            return new ParsedDependency(p6[0], p6[1], p6[2], null, p6[3], p6[4], p6[5]);
        }

        // 有 classifier：groupId:artifactId:type:classifier:version:scope:filePath
        final String[] p7 = line.split(":", 7);
        if (p7.length == 7 && isScope.test(p7[5])) {
            return new ParsedDependency(p7[0], p7[1], p7[2], p7[3], p7[4], p7[5], p7[6]);
        }

        // 回退正则
        Matcher matcher = LINE_WITH_CLASSIFIER.matcher(line);
        if (matcher.matches() && isScope.test(matcher.group(6))) {
            return new ParsedDependency(matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4),
                    matcher.group(5), matcher.group(6), matcher.group(7));
        }
        matcher = LINE_WITHOUT_CLASSIFIER.matcher(line);
        if (matcher.matches() && isScope.test(matcher.group(5))) {
            return new ParsedDependency(matcher.group(1), matcher.group(2), matcher.group(3), null,
                    matcher.group(4), matcher.group(5), matcher.group(6));
        }

        LOGGER.debug("无法解析依赖行: {}", line);
        return null;
    }

    // --- dependency:tree 解析与仲裁增强 ---
    private void runMavenDependencyTree(final Path workDir, final Path pomPath, final String moduleSelector,
            final Path outputFile, final List<String> excludeArtifactIds, final List<String> excludeGroupIds)
            throws IOException {
        final List<String> command = buildTreeCommand(pomPath, moduleSelector, outputFile, excludeArtifactIds,
                excludeGroupIds);
        LOGGER.info("执行 Maven 命令: {}", String.join(" ", command));
        final ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        final Process process = builder.start();
        final StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
                LOGGER.debug(line);
            }
        }
        final int exit = waitFor(process);
        if (exit != 0) {
            LOGGER.error("Maven 命令执行失败，输出如下:\n{}", output);
            throw new IllegalStateException("Maven 命令执行失败，退出码:" + exit);
        }
    }

    private List<String> buildTreeCommand(final Path pomPath, final String moduleSelector, final Path outputFile,
            final List<String> excludeArtifactIds, final List<String> excludeGroupIds) {
        final List<String> base = new ArrayList<>();
        if (isWindows()) {
            base.add("cmd.exe");
            base.add("/c");
            base.add("mvn");
        } else {
            base.add("mvn");
        }
        base.add("-f");
        base.add(pomPath.toAbsolutePath().toString());
        if (moduleSelector != null && !moduleSelector.isEmpty()) {
            base.add("-pl");
            base.add(moduleSelector);
            base.add("-am");
        }
        base.add("-U");
        base.add("dependency:tree");
        base.add("-Dscope=compile");
        base.add("-Dverbose");
        base.add("-DoutputType=text");
        final String _ex = buildTreeExcludes(excludeArtifactIds, null);
        if (_ex != null && !_ex.isEmpty()) {
            base.add("-Dexcludes=" + _ex);
        }
        base.add("-DappendOutput=false");
        base.add("-DoutputFile=" + outputFile.toAbsolutePath());
        base.add("-DskipTests");
        if (localRepo != null) {
            base.add("-Dmaven.repo.local=" + localRepo.toAbsolutePath());
        }
        return base;
    }

    private String buildTreeExcludes(final java.util.List<String> excludeArtifactIds,
            final java.util.List<String> excludeGroupIds) {
        final java.util.List<String> parts = new java.util.ArrayList<>();
        if (excludeArtifactIds != null) {
            for (final String id : excludeArtifactIds) {
                if (id != null) {
                    final String t = id.trim();
                    if (!t.isEmpty())
                        parts.add("*:" + t);
                }
            }
        }
        if (excludeGroupIds != null) {
            for (final String g : excludeGroupIds) {
                if (g != null) {
                    final String t = g.trim();
                    if (!t.isEmpty())
                        parts.add(t + ":*");
                }
            }
        }
        return parts.isEmpty() ? "" : String.join(",", parts);
    }

    private static final Pattern PATTERN_OMITTED_CONFLICT = Pattern
            .compile("omitted for conflict with\\s+([^\\)\\s]+)");
    private static final Pattern PATTERN_VERSION_MANAGED = Pattern.compile("version managed from\\s+([^\\)\\s]+)");
    private static final Pattern PATTERN_SELECTED_CONSTRAINT = Pattern
            .compile("version selected from constraint \\[(.*?)\\]");

    private static final class TreeMediation {
        final Map<String, String> winnerVersionByKey = new LinkedHashMap<>();
        final Map<String, String> requestedVersionByKey = new LinkedHashMap<>();
        final Map<String, Set<String>> conflictVersionsByKey = new LinkedHashMap<>();
        final Map<String, Set<String>> observedVersionsByKey = new LinkedHashMap<>();
        final Set<String> directKeys = new LinkedHashSet<>();
    }

    private TreeMediation parseDependencyTreeFile(final Path outputFile) throws IOException {
        final TreeMediation result = new TreeMediation();
        try (BufferedReader reader = Files.newBufferedReader(outputFile)) {
            String raw;
            while ((raw = reader.readLine()) != null) {
                String line = raw.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.startsWith("[") && line.contains("]")) {
                    final int idx = line.indexOf(']');
                    if (idx + 1 < line.length()) {
                        line = line.substring(idx + 1).trim();
                    }
                }
                final int plusIdx = line.indexOf("+- ");
                final int backIdx = line.indexOf("\\- ");
                final int markerIdx = plusIdx >= 0 ? plusIdx : backIdx;
                if (markerIdx < 0) {
                    continue;
                }
                final boolean direct = markerIdx == 0;
                String coordsPart = line.substring(markerIdx + 3).trim();
                String suffix = null;
                final int paren = coordsPart.indexOf(" (");
                if (paren >= 0) {
                    suffix = coordsPart.substring(paren + 2).trim();
                    if (suffix.endsWith(")")) {
                        suffix = suffix.substring(0, suffix.length() - 1);
                    }
                    coordsPart = coordsPart.substring(0, paren).trim();
                }
                final String[] parts = coordsPart.split(":");
                if (parts.length < 4) {
                    continue;
                }
                final String groupId = parts[0];
                final String artifactId = parts[1];
                final String version = parts[3];
                final String componentKey = groupId + ":" + artifactId;
                // 记录观测到的所有版本(xr:只要出现在树中就是观测到的版本)
                result.observedVersionsByKey.computeIfAbsent(componentKey, k -> new LinkedHashSet<>()).add(version);
                // 直依赖：若未被 managed，则默认其版本作为 requested
                if (direct) {
                    result.requestedVersionByKey.putIfAbsent(componentKey, version);
                }

                if (suffix != null && !suffix.isEmpty()) {
                    final Matcher mConflict = PATTERN_OMITTED_CONFLICT.matcher(suffix);
                    if (mConflict.find()) {
                        result.conflictVersionsByKey
                                .computeIfAbsent(componentKey, k -> new LinkedHashSet<>())
                                .add(version);
                    }
                    final Matcher mManaged = PATTERN_VERSION_MANAGED.matcher(suffix);
                    if (mManaged.find()) {
                        result.requestedVersionByKey.put(componentKey, mManaged.group(1));
                    } else {
                        final Matcher mSelected = PATTERN_SELECTED_CONSTRAINT.matcher(suffix);
                        if (mSelected.find()) {
                            // 无需特殊处理，赢家会在未省略节点被记录
                        }
                    }
                }

                final boolean isOmitted = suffix != null && suffix.contains("omitted for");
                if (!isOmitted) {
                    result.winnerVersionByKey.putIfAbsent(componentKey, version);
                    if (direct) {
                        result.directKeys.add(componentKey);
                    }
                }
            }
        }
        return result;
    }

    private List<ResolvedDependency> enrichWithMediation(final List<ResolvedDependency> deps,
            final TreeMediation mediation) {
        final Map<String, ResolvedDependency> byKey = new LinkedHashMap<>();
        for (final ResolvedDependency d : deps) {
            byKey.put(d.getComponentKey(), d);
        }
        final Set<String> allKeys = new LinkedHashSet<>();
        allKeys.addAll(byKey.keySet());
        allKeys.addAll(mediation.winnerVersionByKey.keySet());

        final List<ResolvedDependency> enriched = new ArrayList<>(allKeys.size());
        for (final String key : allKeys) {
            final int idx = key.indexOf(":");
            if (idx <= 0)
                continue;
            final String groupId = key.substring(0, idx);
            final String artifactId = key.substring(idx + 1);

            final ResolvedDependency base = byKey.get(key);
            final String resolved = mediation.winnerVersionByKey.getOrDefault(key,
                    base == null ? null : base.getResolvedVersion());
            final String requested = mediation.requestedVersionByKey.getOrDefault(key,
                    base == null ? null : base.getRequestedVersion());
            final boolean transitive = !mediation.directKeys.contains(key);
            final Set<String> observed = mediation.observedVersionsByKey.getOrDefault(key, new LinkedHashSet<>());
            final Set<String> extraConflicts = new LinkedHashSet<>(
                    mediation.conflictVersionsByKey.getOrDefault(key, new LinkedHashSet<>()));
            for (final String v : observed) {
                if (resolved != null && v != null && !resolved.equals(v)) {
                    extraConflicts.add(v);
                }
            }
            final List<String> conflicts = new ArrayList<>(extraConflicts);
            final ResolvedDependency.Builder b = ResolvedDependency.builder(groupId, artifactId)
                    .requestedVersion(requested == null ? resolved : requested)
                    .resolvedVersion(resolved)
                    .scope(base == null ? null : base.getScope())
                    .classifier(base == null ? null : base.getClassifier())
                    .transitive(transitive)
                    .conflict(!conflicts.isEmpty())
                    .conflictVersions(conflicts)
                    .jarPath(base == null ? null : base.getFilePath());
            enriched.add(b.build());
        }
        return enriched;
    }

    private static final class ParsedDependency {

        private final String groupId;
        private final String artifactId;
        private final String type;
        private final String classifier;
        private final String version;
        private final String scope;
        private final String filePath;

        private ParsedDependency(final String groupId, final String artifactId, final String type,
                final String classifier, final String version, final String scope,
                final String filePath) {
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.type = type;
            this.classifier = classifier;
            this.version = version;
            this.scope = scope;
            this.filePath = filePath == null ? null : filePath.trim();
        }

        public String getGroupId() {
            return groupId;
        }

        public String getArtifactId() {
            return artifactId;
        }

        public String getVersion() {
            return version;
        }

        public String getScope() {
            return scope;
        }

        public String getClassifier() {
            return classifier;
        }

        public String getFilePath() {
            return filePath;
        }
    }
}

