package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.ParsingSummary;

import java.util.*;

/**
 * Explicitly model internal Module -> Module dependencies.
 *
 * For each module, create DEPENDS_ON_MODULE edges to other modules detected
 * from the POM. Direct edges (declared in the POM) are marked transitive=false,
 * and transitive closure edges are marked transitive=true. Duplicates are avoided.
 */
public final class ModuleDependenciesSection implements GraphSection {

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        if (summary == null || ctx == null) return;
        final GraphAccumulator acc = ctx.getAccumulator();
        if (acc == null) return;
        final GraphNodeReference src = ctx.getModuleRef();
        if (src == null) return; // no module context

        final List<String> closure = nonNullList(summary.getInternalModuleNames());
        final Set<String> direct = new LinkedHashSet<>(nonNullList(summary.getInternalModuleDirectNames()));

        final String versionId = ctx.getVersionId();
        final Set<String> emitted = new LinkedHashSet<>();

        // Direct edges first
        for (final String dep : direct) {
            final GraphNodeReference dst = moduleRef(versionId, dep);
            if (dst == null) continue;
            final Map<String, Object> props = new LinkedHashMap<>();
            props.put("transitive", Boolean.FALSE);
            acc.mergeRelationship("DEPENDS_ON_MODULE", src, dst, props, null);
            emitted.add(dep);
        }

        // Then transitive edges (closure - direct)
        for (final String dep : closure) {
            if (dep == null || emitted.contains(dep)) continue;
            final GraphNodeReference dst = moduleRef(versionId, dep);
            if (dst == null) continue;
            final Map<String, Object> props = new LinkedHashMap<>();
            props.put("transitive", Boolean.TRUE);
            acc.mergeRelationship("DEPENDS_ON_MODULE", src, dst, props, null);
        }
    }

    private GraphNodeReference moduleRef(final String versionId, final String moduleName) {
        if (versionId == null || moduleName == null || moduleName.trim().isEmpty()) return null;
        final String uid = versionId + "::" + moduleName;
        return new GraphNodeReference("Module", "uid", uid);
    }

    private static List<String> nonNullList(final List<String> list) {
        return list == null ? java.util.Collections.emptyList() : list;
    }
}
