package com.example.cia.parser;

import com.example.cia.parser.config.ParserConfigLoader;
import com.example.cia.parser.config.ParserRuntimeConfig;
import com.example.cia.parser.config.ParsingOptions;
import com.example.cia.parser.config.TradeCodeConfig;
import com.example.cia.parser.config.TradeCodeParsingOptions;
import com.example.cia.parser.graph.GraphModel;
import com.example.cia.parser.graph.GraphWriter;
import com.example.cia.parser.graph.GraphWriterFactory;
import com.example.cia.parser.maven.DependencyResolutionResult;
import com.example.cia.parser.maven.MavenDependencyResolver;
import com.example.cia.parser.maven.ResolvedDependency;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.ParsingSummary;
import com.example.cia.parser.project.ModuleCoordinates;
import com.example.cia.parser.project.ProjectModule;
import com.example.cia.parser.project.ProjectScanner;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import com.example.cia.parser.graph.GraphModelBuilder;
import com.example.cia.parser.engine.ProjectParserImpl;

/**
 * Parser orchestrator (next engine only).
 */
@Component
public final class ParserApp implements CommandLineRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(ParserApp.class);
    private final GraphWriterFactory writerFactory;

    public ParserApp(GraphWriterFactory writerFactory) {
        this.writerFactory = writerFactory;
    }

    @Override
    public void run(String... args) {
        run();
    }

    public void run() {
        final ParserRuntimeConfig config = ParserConfigLoader.loadConfig();
        validateConfig(config);

        final Path projectRoot = Paths.get(config.getSourceRoot()).toAbsolutePath().normalize();
        LOGGER.info("Project root: {}", projectRoot);

        final List<ProjectModule> modules = new ProjectScanner().scanModules(projectRoot, config.getModuleIncludes());
        if (modules.isEmpty()) {
            LOGGER.warn("No modules detected exit.");
            return;
        }

        final Map<String, String> moduleSelectors = new HashMap<>();
        final List<String> jarOrWarModuleSelectors = collectJarOrWarModuleSelectors(projectRoot, modules,
                moduleSelectors);

        final Map<String, ProjectModule> internalModuleByGA = indexInternalModulesByGA(modules);
        final List<String> internalArtifactIds = collectInternalArtifactIds(modules);
        final List<String> internalGroupIds = collectInternalGroupIds(modules);

        final DependencyResolutionResult dependencyResult = new MavenDependencyResolver()
                .resolveDependencies(projectRoot, jarOrWarModuleSelectors, internalArtifactIds, internalGroupIds);

        final Map<String, ParsingSummary> summaryByModule = new HashMap<>();
        int totalClasses = 0;
        int totalSql = 0;

        final List<ProjectModule> orderedModules = topoSortModules(modules);
        // Build internal module dependency maps (direct and transitive closure)
        final Map<String, java.util.Set<String>> internalDirectDeps = computeInternalDirectDeps(modules);
        final Map<String, java.util.Set<String>> internalClosureDeps = computeInternalClosureDeps(internalDirectDeps);
        for (final ProjectModule module : orderedModules) {
            final ModuleCoordinates coordinates = module.getCoordinates();
            final String selector = moduleSelectors.getOrDefault(module.getName(), module.getName());

            final List<ResolvedDependency> resolvedDeps = dependencyResult.getDependenciesForModule(selector);
            final List<ModuleComponentDependency> moduleDependencies = convertDependencies(resolvedDeps);

            final List<Path> additionalSourceRoots = resolvedDeps.stream()
                    .filter(d -> {
                        final String sc = d.getScope();
                        return sc == null || sc.equals("compile") || sc.equals("provided") || sc.equals("runtime");
                    })
                    .map(d -> d.getGroupId() + ":" + d.getArtifactId())
                    .map(internalModuleByGA::get)
                    .filter(Objects::nonNull)
                    .map(ProjectModule::getSourcePath)
                    .filter(p -> p != null && !p.equals(module.getSourcePath()))
                    .distinct()
                    .collect(Collectors.toList());

            final List<Path> moduleJarFiles = resolvedDeps.stream()
                    .map(ResolvedDependency::getFilePath)
                    .filter(p -> p != null && java.nio.file.Files.isRegularFile(p))
                    .distinct()
                    .collect(Collectors.toList());

            LOGGER.info("Module {}: deps {}, jars {}", module.getName(), moduleDependencies.size(),
                    moduleJarFiles.size());

            final ParsingOptions options = ParsingOptions.builder()
                    .versionId(config.getVersionId())
                    .sourceRoot(module.getSourcePath())
                    .resourcesRoot(module.getResourcesPath())
                    .jarFiles(moduleJarFiles)
                    .additionalSourceRoots(additionalSourceRoots)
                    .moduleName(module.getName())
                    .moduleGroupId(coordinates == null ? null : coordinates.getGroupId())
                    .moduleArtifactId(coordinates == null ? null : coordinates.getArtifactId())
                    .moduleVersion(coordinates == null ? null : coordinates.getVersion())
                    .modulePackaging(coordinates == null ? null : coordinates.getPackaging())
                    .moduleDependencies(moduleDependencies)
                    .internalModuleNames(new java.util.ArrayList<>(internalClosureDeps.getOrDefault(module.getName(), java.util.Collections.emptySet())))
                    .internalModuleDirectNames(new java.util.ArrayList<>(internalDirectDeps.getOrDefault(module.getName(), java.util.Collections.emptySet())))
                    .tradeCodeOptions(buildTradeCodeOptions(config.getTradeCode()))
                    .build();

            LOGGER.info("Parsing module: {}", module.getName());
            final ParsingSummary summary = new ProjectParserImpl().parseProject(options);
            summaryByModule.put(module.getName(), summary);
            totalClasses += summary.getClasses().size();
            totalSql += summary.getSqlStatements().size();
            LOGGER.info("Module {} done: class nodes {}, SQL nodes {}", module.getName(),
                    summary.getClasses().size(), summary.getSqlStatements().size());
        }

        LOGGER.info("All done: modules {}, class nodes {}, SQL nodes {}", orderedModules.size(), totalClasses,
                totalSql);
        logDetail(summaryByModule);
        ingestGraph(config, summaryByModule);
    }

    private void validateConfig(final ParserRuntimeConfig config) {
        if (config.getSourceRoot() == null || config.getSourceRoot().trim().isEmpty()) {
            throw new IllegalStateException("sourceRoot must not be empty");
        }
        if (config.getVersionId() == null || config.getVersionId().trim().isEmpty()) {
            throw new IllegalStateException("versionId must not be empty");
        }
    }

    private List<ModuleComponentDependency> convertDependencies(final List<ResolvedDependency> dependencies) {
        return dependencies.stream()
                .map(dep -> ModuleComponentDependency.builder(dep.getGroupId(), dep.getArtifactId())
                        .requestedVersion(dep.getRequestedVersion())
                        .resolvedVersion(dep.getResolvedVersion())
                        .scope(dep.getScope())
                        .classifier(dep.getClassifier())
                        .transitive(dep.isTransitive())
                        .conflict(dep.isConflict())
                        .conflictVersions(dep.getConflictVersions())
                        .jarPath(dep.getFilePath())
                        .build())
                .collect(Collectors.toList());
    }

    private TradeCodeParsingOptions buildTradeCodeOptions(final TradeCodeConfig tradeCodeConfig) {
        final TradeCodeConfig effective = tradeCodeConfig == null ? new TradeCodeConfig() : tradeCodeConfig;
        final TradeCodeParsingOptions.Builder builder = TradeCodeParsingOptions.builder()
                .detectionEnabled(effective.isDetectionEnabled());
        final TradeCodeConfig.UnifiedEntryConfig unified = effective.getUnifiedEntry();
        if (unified != null) {
            builder.unifiedEntry(unified.isEnabled(), unified.getRoutes());
        }
        return builder.build();
    }

    private void logDetail(final Map<String, ParsingSummary> summaryByModule) {
        summaryByModule.forEach((module, summary) -> {
            final List<String> methodNames = new ArrayList<>();
            for (final ParsedClass parsedClass : summary.getClasses()) {
                parsedClass.getMethods().forEach(method -> methodNames.add(method.getMethodFqn()));
            }
            LOGGER.info("Module {} methods: {}", module, methodNames.size());
            LOGGER.debug("Methods: {}", methodNames);

            final List<String> sqlIds = new ArrayList<>();
            for (final ParsedSqlStatement sqlStatement : summary.getSqlStatements()) {
                sqlIds.add(sqlStatement.getIdentifier());
            }
            LOGGER.info("Module {} SQLs: {}", module, sqlIds.size());
            LOGGER.debug("SQL IDs: {}", sqlIds);
        });
    }

    private void ingestGraph(final ParserRuntimeConfig config, final Map<String, ParsingSummary> summaryByModule) {
        final GraphWriterFactory writerFactory = this.writerFactory;
        final GraphModelBuilder builder = new GraphModelBuilder(
                config.getBytecode());
        final GraphModel graphModel = builder.build(config.getVersionId(), summaryByModule);

        final Optional<GraphWriter> writerOptional = writerFactory.createIfEnabled(config.getGraphIngest());
        if (!writerOptional.isPresent()) {
            LOGGER.info("Graph ingest disabled ï¿?skip writing graph.");
            return;
        }
        try (GraphWriter writer = writerOptional.get()) {
            writer.write(graphModel);
        }
    }

    // ----- Helpers (module selection, topo sort, internal deps) -----

    private List<String> collectJarOrWarModuleSelectors(final Path projectRoot,
            final List<ProjectModule> modules,
            final Map<String, String> moduleSelectors) {
        final List<String> jarOrWarSelectors = new ArrayList<>();
        for (final ProjectModule module : modules) {
            final ModuleCoordinates coordinates = module.getCoordinates();
            final String selector = buildModuleSelector(projectRoot, module);
            moduleSelectors.put(module.getName(), selector);
            final String packaging = coordinates == null ? "jar" : coordinates.getPackaging();
            if ("jar".equalsIgnoreCase(packaging) || "war".equalsIgnoreCase(packaging)) {
                jarOrWarSelectors.add(selector);
            }
        }
        return jarOrWarSelectors;
    }

    private String buildModuleSelector(final Path projectRoot, final ProjectModule module) {
        final Path normalizedProject = projectRoot.toAbsolutePath().normalize();
        final Path normalizedModule = module.getModuleRoot().toAbsolutePath().normalize();
        if (!normalizedModule.startsWith(normalizedProject)) {
            return module.getName();
        }
        final Path relative = normalizedProject.relativize(normalizedModule);
        final String selector = relative.toString().replace('\\', '/');
        return selector.isEmpty() ? module.getName() : selector;
    }

    private Map<String, ProjectModule> indexInternalModulesByGA(final List<ProjectModule> modules) {
        final Map<String, ProjectModule> map = new HashMap<>();
        for (final ProjectModule m : modules) {
            final ModuleCoordinates c = m.getCoordinates();
            if (c != null && c.getGroupId() != null && c.getArtifactId() != null) {
                map.put(c.getGroupId() + ":" + c.getArtifactId(), m);
            }
        }
        return map;
    }

    private List<String> collectInternalArtifactIds(final List<ProjectModule> modules) {
        return modules.stream()
                .map(ProjectModule::getCoordinates)
                .filter(c -> c != null && c.getArtifactId() != null && !c.getArtifactId().trim().isEmpty())
                .map(ModuleCoordinates::getArtifactId)
                .distinct()
                .collect(Collectors.toList());
    }

    private List<String> collectInternalGroupIds(final List<ProjectModule> modules) {
        return modules.stream()
                .map(ProjectModule::getCoordinates)
                .filter(c -> c != null && c.getGroupId() != null && !c.getGroupId().trim().isEmpty())
                .map(ModuleCoordinates::getGroupId)
                .distinct()
                .collect(Collectors.toList());
    }

    private List<ProjectModule> topoSortModules(final List<ProjectModule> modules) {
        final List<ProjectModule> ordered = new ArrayList<>();
        if (modules == null || modules.isEmpty())
            return ordered;

        final Map<String, ProjectModule> byName = new HashMap<>();
        for (final ProjectModule m : modules)
            byName.put(m.getName(), m);

        final Map<String, String> nameByGA = new HashMap<>();
        for (final ProjectModule m : modules) {
            final ModuleCoordinates c = m.getCoordinates();
            if (c != null && c.getGroupId() != null && c.getArtifactId() != null) {
                nameByGA.put(c.getGroupId() + ":" + c.getArtifactId(), m.getName());
            }
        }

        final Map<String, Set<String>> edges = new HashMap<>();
        final Map<String, Integer> indegree = new HashMap<>();
        for (final ProjectModule m : modules) {
            edges.putIfAbsent(m.getName(), new HashSet<>());
            indegree.putIfAbsent(m.getName(), 0);
        }
        for (final ProjectModule m : modules) {
            final Path pom = m.getModuleRoot().resolve("pom.xml");
            final Set<String> deps = readInternalModuleDeps(pom, nameByGA);
            for (final String depName : deps) {
                if (!byName.containsKey(depName))
                    continue;
                // edge: dep -> m
                edges.get(depName).add(m.getName());
                indegree.merge(m.getName(), 1, Integer::sum);
            }
        }

        final ArrayDeque<String> q = new ArrayDeque<>();
        for (final Map.Entry<String, Integer> e : indegree.entrySet()) {
            if (e.getValue() == 0)
                q.add(e.getKey());
        }
        while (!q.isEmpty()) {
            final String name = q.poll();
            final ProjectModule m = byName.get(name);
            if (m != null)
                ordered.add(m);
            for (final String to : edges.getOrDefault(name, new HashSet<>())) {
                final Integer degObj = indegree.merge(to, Integer.valueOf(-1), (a, b) -> Integer.valueOf(a + b));
                if (degObj != null && degObj == 0)
                    q.add(to);
            }
        }
        if (ordered.size() < modules.size()) {
            final Set<String> seen = ordered.stream().map(ProjectModule::getName).collect(Collectors.toSet());
            for (final ProjectModule m : modules) {
                if (!seen.contains(m.getName()))
                    ordered.add(m);
            }
        }
        return ordered;
    }

    private Set<String> readInternalModuleDeps(final Path pomPath, final Map<String, String> nameByComponentKey) {
        final Set<String> result = new HashSet<>();
        if (pomPath == null || !java.nio.file.Files.isRegularFile(pomPath)) {
            return result;
        }
        try {
            final javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory
                    .newInstance();
            factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            final javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            final org.w3c.dom.Document doc = builder.parse(pomPath.toFile());
            final org.w3c.dom.Element project = doc.getDocumentElement();
            final org.w3c.dom.NodeList depsList = project.getElementsByTagName("dependencies");
            for (int i = 0; i < depsList.getLength(); i++) {
                final org.w3c.dom.Node n = depsList.item(i);
                if (!(n instanceof org.w3c.dom.Element) || n.getParentNode() != project)
                    continue;
                final org.w3c.dom.Element depsEl = (org.w3c.dom.Element) n;
                final org.w3c.dom.NodeList depNodes = depsEl.getElementsByTagName("dependency");
                for (int j = 0; j < depNodes.getLength(); j++) {
                    final org.w3c.dom.Node dn = depNodes.item(j);
                    if (!(dn instanceof org.w3c.dom.Element) || dn.getParentNode() != depsEl)
                        continue;
                    final org.w3c.dom.Element dEl = (org.w3c.dom.Element) dn;
                    final String g = directChildText(dEl, "groupId");
                    final String a = directChildText(dEl, "artifactId");
                    if (g == null || a == null)
                        continue;
                    final String name = nameByComponentKey.get(g + ":" + a);
                    if (name != null)
                        result.add(name);
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private String directChildText(final org.w3c.dom.Element parent, final String tag) {
        final org.w3c.dom.NodeList list = parent.getElementsByTagName(tag);
        for (int i = 0; i < list.getLength(); i++) {
            final org.w3c.dom.Node node = list.item(i);
            if (node.getParentNode() == parent) {
                final String v = node.getTextContent();
                return v == null ? null : v.trim();
            }
        }
        return null;
    }




    private Map<String, Set<String>> computeInternalDirectDeps(final List<ProjectModule> modules) {
        final Map<String, String> nameByGA = new HashMap<>();
        for (final ProjectModule m : modules) {
            final ModuleCoordinates c = m.getCoordinates();
            if (c != null && c.getGroupId() != null && c.getArtifactId() != null) {
                nameByGA.put(c.getGroupId() + ":" + c.getArtifactId(), m.getName());
            }
        }
        final Map<String, Set<String>> direct = new HashMap<>();
        for (final ProjectModule m : modules) {
            final Path pom = m.getModuleRoot().resolve("pom.xml");
            final Set<String> deps = readInternalModuleDeps(pom, nameByGA);
            direct.put(m.getName(), new HashSet<>(deps));
        }
        return direct;
    }

    private Map<String, Set<String>> computeInternalClosureDeps(final Map<String, Set<String>> direct) {
        final Map<String, Set<String>> closure = new HashMap<>();
        for (final String src : direct.keySet()) {
            final Set<String> visited = new HashSet<>();
            final ArrayDeque<String> q = new ArrayDeque<>();
            for (final String d : direct.getOrDefault(src, java.util.Collections.emptySet())) {
                if (visited.add(d)) q.add(d);
            }
            while (!q.isEmpty()) {
                final String cur = q.poll();
                for (final String nxt : direct.getOrDefault(cur, java.util.Collections.emptySet())) {
                    if (visited.add(nxt)) q.add(nxt);
                }
            }
            visited.remove(src);
            closure.put(src, visited);
        }
        return closure;
    }
}
