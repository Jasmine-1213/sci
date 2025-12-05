package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsingSummary;

import java.nio.file.Path;
import java.util.*;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedMethod;
import com.example.cia.parser.model.ParsedAnnotation;

/**
 * Application section: create Application node for deployable modules.
 * More accurate detection: treat WAR as deployable; for JAR, require either a
 * main method or a Spring Boot @SpringBootApplication annotated class.
 */
public final class ApplicationSection implements GraphSection {

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        if (summary == null || ctx == null)
            return;
        final String packaging = safeLower(summary.getModulePackaging());
        if (!shouldCreateApplication(summary, packaging))
            return;

        final GraphAccumulator acc = ctx.getAccumulator();
        final String versionId = ctx.getVersionId();
        final String moduleName = summary.getModuleName();
        if (moduleName == null || moduleName.trim().isEmpty())
            return;

        final String appUid = versionId + "::app::" + moduleName;
        final GraphNodeReference appRef = new GraphNodeReference("Application", "uid", appUid);
        final Map<String, Object> appProps = new LinkedHashMap<>();
        appProps.put("uid", appUid);
        appProps.put("name", moduleName);
        appProps.put("packaging", packaging);
        appProps.put("ownerId", versionId);
        final List<String> detectedBy = new ArrayList<>();
        if ("war".equals(packaging))
            detectedBy.add("packaging:war");
        if (hasSpringBootApplication(summary))
            detectedBy.add("spring-boot-annotation");
        if (hasMainMethod(summary))
            detectedBy.add("main-method");
        if (!detectedBy.isEmpty())
            appProps.put("detectedBy", detectedBy);
        acc.mergeNode(appRef, appProps);

        // Link application to its module
        if (ctx.getModuleRef() != null) {
            acc.mergeRelationship("CONTAINS_MODULE", appRef, ctx.getModuleRef(), Collections.emptyMap(), null);
        }

        // Link application to used component versions (runtime-relevant scopes only)
        final List<ModuleComponentDependency> deps = summary.getModuleDependencies();
        if (deps != null) {
            for (final ModuleComponentDependency d : deps) {
                final String sc = d.getScope();
                if (sc != null) {
                    final String s = sc.trim().toLowerCase(Locale.ENGLISH);
                    if (!s.equals("compile") && !s.equals("provided") && !s.equals("runtime"))
                        continue;
                }
                final String gav = nonEmpty(d.getResolvedGav(), d.getRequestedGav());
                if (gav == null || gav.trim().isEmpty())
                    continue;
                final GraphNodeReference verRef = new GraphNodeReference("ComponentVersion", "gav", gav);
                final Map<String, Object> relProps = new LinkedHashMap<>();
                if (d.getRequestedVersion() != null)
                    relProps.put("requestedVersion", d.getRequestedVersion());
                if (d.getResolvedVersion() != null)
                    relProps.put("resolvedVersion", d.getResolvedVersion());
                if (d.getScope() != null)
                    relProps.put("scope", d.getScope());
                if (d.getClassifier() != null)
                    relProps.put("classifier", d.getClassifier());
                relProps.put("transitive", d.isTransitive());
                relProps.put("conflict", d.isConflict());
                if (d.getConflictVersions() != null && !d.getConflictVersions().isEmpty()) {
                    relProps.put("conflictVersions", new ArrayList<>(d.getConflictVersions()));
                }
                relProps.put("componentKey", d.getComponentKey());
                acc.mergeRelationship("USES", appRef, verRef, relProps, null);
            }
        }
    }

    private boolean shouldCreateApplication(final ParsingSummary summary, final String packaging) {
        final String p = safeLower(packaging);
        if (p == null || p.isEmpty())
            return false;
        if ("war".equals(p))
            return true; // typically deployable
        if ("jar".equals(p) || "boot-jar".equals(p)) {
            return hasSpringBootApplication(summary) || hasMainMethod(summary);
        }
        return false;
    }

    private boolean hasMainMethod(final ParsingSummary summary) {
        if (summary == null || summary.getClasses() == null)
            return false;
        for (final ParsedClass pc : summary.getClasses()) {
            for (final ParsedMethod pm : pc.getMethods()) {
                if (!"main".equals(pm.getName()))
                    continue;
                final List<String> mods = pm.getModifiers();
                final boolean pub = mods != null && mods.stream().anyMatch(m -> "public".equalsIgnoreCase(m));
                final boolean stat = mods != null && mods.stream().anyMatch(m -> "static".equalsIgnoreCase(m));
                if (pub && stat)
                    return true;
            }
        }
        return false;
    }

    private boolean hasSpringBootApplication(final ParsingSummary summary) {
        if (summary == null || summary.getClasses() == null)
            return false;
        for (final ParsedClass pc : summary.getClasses()) {
            for (final ParsedAnnotation an : pc.getAnnotations()) {
                final String qn = an.getQualifiedName();
                final String n = an.getName();
                if ("SpringBootApplication".equals(n))
                    return true;
                if (qn != null && qn.equals("org.springframework.boot.autoconfigure.SpringBootApplication"))
                    return true;
            }
        }
        return false;
    }

    private String safeLower(final String s) {
        return s == null ? null : s.trim().toLowerCase(java.util.Locale.ENGLISH);
    }

    private static String nonEmpty(final String a, final String b) {
        return (a != null && !a.trim().isEmpty()) ? a : ((b != null && !b.trim().isEmpty()) ? b : null);
    }
}