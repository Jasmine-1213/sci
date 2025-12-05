package com.example.cia.parser.graph;

import com.example.cia.ingest.model.GraphNode;
import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.ingest.model.GraphRelationship;
import com.example.cia.parser.config.BytecodeConfig;
import com.example.cia.parser.model.ParsingSummary;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.graph.sections.AnnotationSection;
import com.example.cia.parser.graph.sections.ApplicationSection;
import com.example.cia.parser.graph.sections.BytecodeSection;
import com.example.cia.parser.graph.sections.ClassAndMembersSection;
import com.example.cia.parser.graph.sections.DependenciesSection;
import com.example.cia.parser.graph.sections.HttpSection;
import com.example.cia.parser.graph.sections.MethodCallsSection;
import com.example.cia.parser.graph.sections.ModuleDependenciesSection;
import com.example.cia.parser.graph.sections.SqlSection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Graph model builder orchestrating section-based construction.
 */
public final class GraphModelBuilder {

    private final BytecodeConfig bytecodeConfig;

    public GraphModelBuilder() {
        this(new BytecodeConfig());
    }

    public GraphModelBuilder(final BytecodeConfig bytecodeConfig) {
        this.bytecodeConfig = (bytecodeConfig == null) ? new BytecodeConfig() : bytecodeConfig;
    }

    public GraphModel build(final String versionId,
            final Map<String, ParsingSummary> summaryByModule) {
        Objects.requireNonNull(versionId, "versionId");
        final GraphAccumulator acc = new GraphAccumulator();
        final GraphNodeReference versionRef = new GraphNodeReference("Version", "uid", versionId);
        acc.mergeNode(versionRef, mapOf("uid", versionId));

        if (summaryByModule != null) {
            summaryByModule.forEach((moduleName, summary) -> {
                if (summary == null)
                    return;
                final GraphNodeReference moduleRef = createModule(versionId, summary, acc, versionRef);
                runSections(versionId, summary, acc, versionRef, moduleRef);
            });
        }
        return acc.toGraphModel();
    }

    private GraphNodeReference createModule(final String versionId,
            final ParsingSummary summary,
            final GraphAccumulator acc,
            final GraphNodeReference versionRef) {
        final String moduleName = summary.getModuleName();
        if (moduleName == null || moduleName.isEmpty())
            return null;
        final String uid = versionId + "::" + moduleName;
        final GraphNodeReference moduleRef = new GraphNodeReference("Module", "uid", uid);
        final Map<String, Object> props = new LinkedHashMap<>();
        props.put("uid", uid);
        props.put("name", moduleName);
        props.put("groupId", summary.getModuleGroupId());
        props.put("artifactId", summary.getModuleArtifactId());
        props.put("version", summary.getModuleVersion());
        props.put("packaging", summary.getModulePackaging());
        props.put("gav", buildModuleGav(summary));
        props.put("ownerId", versionId);
        acc.mergeNode(moduleRef, props);
        acc.mergeRelationship("HAS_MODULE", versionRef, moduleRef, Collections.emptyMap(), null);
        return moduleRef;
    }

    private String buildModuleGav(final ParsingSummary summary) {
        if (summary.getModuleGroupId() == null || summary.getModuleArtifactId() == null)
            return null;
        final String version = summary.getModuleVersion() == null ? "" : summary.getModuleVersion();
        return summary.getModuleGroupId() + ":" + summary.getModuleArtifactId() + ":" + version;
    }

    private void runSections(final String versionId,
            final ParsingSummary summary,
            final GraphAccumulator acc,
            final GraphNodeReference versionRef,
            final GraphNodeReference moduleRef) {
                
        final List<GraphSection> sections = new ArrayList<>();
        sections.add(new ApplicationSection());
        sections.add(new ModuleDependenciesSection());
        sections.add(new DependenciesSection());
        sections.add(new ClassAndMembersSection());
        sections.add(new AnnotationSection());
        sections.add(new MethodCallsSection());
        sections.add(new BytecodeSection());
        sections.add(new SqlSection());
        sections.add(new HttpSection());

        final GraphBuildContext ctx = new GraphBuildContext(
                versionId, summary.getModuleName(), versionRef, moduleRef, acc, this.bytecodeConfig);

        for (final GraphSection s : sections) {
            try {
                s.build(summary, ctx);
            } catch (Throwable ex) {
                // keep building next section
            }
        }
    }

    private Map<String, Object> mapOf(final String k, final Object v) {
        final Map<String, Object> m = new LinkedHashMap<>();
        m.put(k, v);
        return m;
    }

    // Local accumulator (decoupled from legacy builder)
    public static final class GraphAccumulator {
        private final Map<String, NodePayload> nodes = new LinkedHashMap<>();
        private final Map<String, RelationshipPayload> relationships = new LinkedHashMap<>();

        public void mergeNode(final GraphNodeReference reference, final Map<String, Object> additionalProperties) {
            final String key = nodeKey(reference);
            final NodePayload payload = nodes.computeIfAbsent(key, k -> new NodePayload(reference));
            payload.merge(additionalProperties);
        }

        public void mergeRelationship(final String type, final GraphNodeReference start, final GraphNodeReference end,
                final Map<String, Object> additionalProperties, final Integer lineNumber) {
            final String key = relationshipKey(type, start, end);
            final RelationshipPayload payload = relationships.computeIfAbsent(key,
                    k -> new RelationshipPayload(type, start, end));
            payload.merge(additionalProperties);
            if (lineNumber != null)
                payload.addLineNumber(lineNumber);
        }

        public GraphModel toGraphModel() {
            final List<GraphNode> nodeList = new ArrayList<>();
            for (final NodePayload p : nodes.values())
                nodeList.add(p.toGraphNode());
            final List<GraphRelationship> relList = new ArrayList<>();
            for (final RelationshipPayload p : relationships.values())
                relList.add(p.toGraphRelationship());
            return new GraphModel(nodeList, relList);
        }

        private String nodeKey(final GraphNodeReference ref) {
            return ref.getLabel() + "::" + ref.getKeyProperty() + "::" + String.valueOf(ref.getKeyValue());
        }

        private String relationshipKey(final String type, final GraphNodeReference start,
                final GraphNodeReference end) {
            return type + "::" + nodeKey(start) + "->" + nodeKey(end);
        }

        private static final class NodePayload {
            private final GraphNodeReference ref;
            private final Map<String, Object> props = new LinkedHashMap<>();

            NodePayload(final GraphNodeReference ref) {
                this.ref = ref;
            }

            void merge(final Map<String, Object> more) {
                if (more != null)
                    props.putAll(more);
            }

            GraphNode toGraphNode() {
                return new GraphNode(ref, new LinkedHashMap<>(props));
            }
        }

        private static final class RelationshipPayload {
            private final String type;
            private final GraphNodeReference start;
            private final GraphNodeReference end;
            private final Map<String, Object> props = new LinkedHashMap<>();
            private final List<Integer> lines = new ArrayList<>();

            RelationshipPayload(final String type, final GraphNodeReference start, final GraphNodeReference end) {
                this.type = type;
                this.start = start;
                this.end = end;
            }

            void merge(final Map<String, Object> more) {
                if (more != null)
                    props.putAll(more);
            }

            void addLineNumber(final Integer line) {
                if (line != null && line.intValue() >= 0)
                    lines.add(line);
            }

            GraphRelationship toGraphRelationship() {
                // return new GraphRelationship(type, start, end,
                // new java.util.LinkedHashMap<>(props));
                final Map<String, Object> relationshipProps = new java.util.LinkedHashMap<>(props);
                if (!lines.isEmpty()) {
                    final Set<Integer> uniq = new java.util.LinkedHashSet<>(lines);
                    final List<Integer> sorted = new java.util.ArrayList<>(uniq);
                    Collections.sort(sorted);
                    // 与旧版保持一致：写入 lineNumbers
                    relationshipProps.put("lineNumbers", sorted);
                    // 可选：提供一个首行号，方便需要单值的场景
                    relationshipProps.put("lineNumber", sorted.get(0));
                }
                return new GraphRelationship(type, start, end, relationshipProps);
            }
        }
    }
}
