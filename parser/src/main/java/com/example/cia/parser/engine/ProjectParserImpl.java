package com.example.cia.parser.engine;

import com.example.cia.parser.config.ParsingOptions;
import com.example.cia.parser.exception.ParserException;
import com.example.cia.parser.model.HttpServiceEndpoint;
import com.example.cia.parser.model.JavaSourceSummary;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.ParsingSummary;
import com.github.javaparser.JavaParser;
import com.example.cia.parser.service.SqlArtifactParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JavaParserTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JarTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Default project parser: single-pass AST per file, plugin-ready.
 */
public final class ProjectParserImpl implements ProjectParser {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectParserImpl.class);

    private final AstWalker walker = new AstWalker();

    @Override
    public ParsingSummary parseProject(final ParsingOptions options) {
        Objects.requireNonNull(options, "options");
        options.validate();

        final CombinedTypeSolver typeSolver = buildTypeSolver(options);
        final JavaParser javaParser = createJavaParser(typeSolver);

        final List<ParsedClass> classes = new ArrayList<>();
        final List<HttpServiceEndpoint> httpServices = new ArrayList<>();
        final List<ParsedSqlStatement> sqlStatements = new ArrayList<>();

        // For now, rely on JavaSourceSummary returned by walker; sinks are no-op
        final PluginSinks sinks = new PluginSinks() {
            @Override
            public void emitSql(final ParsedSqlStatement stmt) {
                /* no-op */ }

            @Override
            public void emitHttp(final HttpServiceEndpoint endpoint) {
                /* no-op */ }
        };

        final Path sourceRoot = options.getSourceRoot();
        final Path resourcesRoot = options.getResourcesRoot();
        final Path mainDir = (sourceRoot != null) ? sourceRoot.getParent() : null;
        final SqlArtifactParser sqlArtifactParser = new SqlArtifactParser();

        final boolean canSingleWalk = (mainDir != null)
                && java.nio.file.Files.isDirectory(mainDir)
                && (resourcesRoot == null || resourcesRoot.toAbsolutePath().normalize()
                    .startsWith(mainDir.toAbsolutePath().normalize()));

        if (canSingleWalk) {
            try (java.util.stream.Stream<java.nio.file.Path> pathStream = java.nio.file.Files.walk(mainDir)) {
                pathStream.filter(java.nio.file.Files::isRegularFile).forEach(path -> {
                    final String lower = path.toString().toLowerCase(java.util.Locale.ENGLISH);
                    if (lower.endsWith(".java")) {
                        final JavaSourceSummary summary = walker.processFile(javaParser, path, options, sinks);
                        classes.addAll(summary.getClasses());
                        httpServices.addAll(summary.getHttpServices());
                        sqlStatements.addAll(summary.getSqlStatements());
                    } else if (lower.endsWith(".xml") || lower.endsWith(".sql")) {
                        sqlStatements.addAll(sqlArtifactParser.parseSqlArtifact(path));
                    }
                });
            } catch (IOException ioException) {
                throw new ParserException("Failed to walk main directory", ioException);
            }
        } else {
            try (java.util.stream.Stream<java.nio.file.Path> pathStream = java.nio.file.Files.walk(sourceRoot)) {
                pathStream.filter(p -> p.toString().endsWith(".java")).forEach(path -> {
                    final JavaSourceSummary summary = walker.processFile(javaParser, path, options, sinks);
                    classes.addAll(summary.getClasses());
                    httpServices.addAll(summary.getHttpServices());
                    sqlStatements.addAll(summary.getSqlStatements());
                });
                // parse resources separately (MyBatis XML, *.sql)
                sqlStatements.addAll(sqlArtifactParser.parseSqlArtifacts(options));
            } catch (IOException ioException) {
                throw new ParserException("Failed to walk source root", ioException);
            }
        }

        final List<ModuleComponentDependency> moduleDependencies = options.getModuleDependencies();

        return new ParsingSummary.Builder()
                .versionId(options.getVersionId())
                .moduleName(options.getModuleName())
                .moduleGroupId(options.getModuleGroupId())
                .moduleArtifactId(options.getModuleArtifactId())
                .moduleVersion(options.getModuleVersion())
                .modulePackaging(options.getModulePackaging())
                .classes(classes)
                .sqlStatements(sqlStatements)
                .httpServices(httpServices)
                .moduleDependencies(moduleDependencies)
                .internalModuleNames(options.getInternalModuleNames())
                .internalModuleDirectNames(options.getInternalModuleDirectNames())
                .build();
    }
    private CombinedTypeSolver buildTypeSolver(final ParsingOptions options) {
        final CombinedTypeSolver typeSolver = new CombinedTypeSolver();
        typeSolver.add(new JavaParserTypeSolver(options.getSourceRoot()));
        for (final Path extraRoot : options.getAdditionalSourceRoots()) {
            try {
                if (extraRoot != null && !extraRoot.equals(options.getSourceRoot())) {
                    typeSolver.add(new JavaParserTypeSolver(extraRoot));
                }
            } catch (Exception ignore) {
            }
        }
        typeSolver.add(new ReflectionTypeSolver());
        for (final Path jarFile : options.getJarFiles()) {
            try {
                typeSolver.add(new JarTypeSolver(jarFile));
            } catch (Exception ioException) {
                // ignore jar resolution errors for now
            }
        }
        return typeSolver;
    }

    private JavaParser createJavaParser(final CombinedTypeSolver typeSolver) {
        final ParserConfiguration configuration = new ParserConfiguration();
        configuration.setSymbolResolver(new JavaSymbolSolver(typeSolver));
        configuration.setStoreTokens(true);
        return new JavaParser(configuration);
    }
}



