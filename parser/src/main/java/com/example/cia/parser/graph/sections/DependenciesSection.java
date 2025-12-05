package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsingSummary;

import java.nio.file.Path;
import java.util.*;

/**
 * Build dependency graph for external components resolved from Maven.
 *
 * Nodes:
 *  - (:Component {key})
 *  - (:ComponentVersion {gav})
 * Relationships:
 *  - (:ComponentVersion)-[:OF]->(:Component)
 *  - (:Module|:Version)-[:DEPENDS_ON {requested, resolved, scope, transitive, conflict, conflictVersions}]->(:ComponentVersion)
 */
public final class DependenciesSection implements GraphSection {

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        if (summary == null) return;
        final List<ModuleComponentDependency> deps = summary.getModuleDependencies();
        if (deps == null || deps.isEmpty()) return;
        final GraphAccumulator acc = ctx.getAccumulator();
        final GraphNodeReference start = ctx.getModuleRef() != null ? ctx.getModuleRef() : ctx.getVersionRef();

        for (final ModuleComponentDependency d : deps) {
            final String componentKey = d.getComponentKey(); // groupId:artifactId
            if (componentKey == null || componentKey.trim().isEmpty()) continue;
            final String requestedGav = d.getRequestedGav();
            final String resolvedGav = d.getResolvedGav();
            final String gav = nonEmpty(resolvedGav, requestedGav);
            if (gav == null || gav.trim().isEmpty()) continue;

            // (:Component)
            final GraphNodeReference compRef = new GraphNodeReference("Component", "key", componentKey);
            final Map<String, Object> compProps = new LinkedHashMap<>();
            compProps.put("key", componentKey);
            compProps.put("groupId", d.getGroupId());
            compProps.put("artifactId", d.getArtifactId());
            acc.mergeNode(compRef, compProps);

            // (:ComponentVersion)
            final GraphNodeReference verRef = new GraphNodeReference("ComponentVersion", "gav", gav);
            final Map<String, Object> verProps = new LinkedHashMap<>();
            verProps.put("gav", gav);
            verProps.put("groupId", d.getGroupId());
            verProps.put("artifactId", d.getArtifactId());
            if (requestedGav != null) verProps.put("requestedGav", requestedGav);
            if (resolvedGav != null) verProps.put("resolvedGav", resolvedGav);
            if (d.getResolvedVersion() != null) verProps.put("version", d.getResolvedVersion());
            final Path jarPath = d.getJarPath();
            if (jarPath != null) verProps.put("jarPath", jarPath.toString());
            acc.mergeNode(verRef, verProps);

            // (:ComponentVersion)-[:OF]->(:Component)
            acc.mergeRelationship("OF", verRef, compRef, Collections.emptyMap(), null);

            // (:Module|:Version)-[:DEPENDS_ON]->(:ComponentVersion)
            final Map<String, Object> relProps = new LinkedHashMap<>();
            if (d.getRequestedVersion() != null) relProps.put("requestedVersion", d.getRequestedVersion());
            if (d.getResolvedVersion() != null) relProps.put("resolvedVersion", d.getResolvedVersion());
            if (d.getScope() != null) relProps.put("scope", d.getScope());
            if (d.getClassifier() != null) relProps.put("classifier", d.getClassifier());
            relProps.put("transitive", d.isTransitive());
            relProps.put("conflict", d.isConflict());
            if (d.getConflictVersions() != null && !d.getConflictVersions().isEmpty()) {
                relProps.put("conflictVersions", new ArrayList<>(d.getConflictVersions()));
            }
            relProps.put("componentKey", componentKey);
            acc.mergeRelationship("DEPENDS_ON", start, verRef, relProps, null);
        }
    }

    private static String nonEmpty(final String a, final String b) {
        return (a != null && !a.trim().isEmpty()) ? a : ((b != null && !b.trim().isEmpty()) ? b : null);
    }
}