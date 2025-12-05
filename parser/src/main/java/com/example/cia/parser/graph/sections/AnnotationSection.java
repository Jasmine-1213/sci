package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.ParsedAnnotation;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedField;
import com.example.cia.parser.model.ParsedMethod;
import com.example.cia.parser.model.ParsingSummary;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Annotation section: (:Class|Field|Method)-[:HAS_ANNOTATION]->(:Annotation)
 */
public final class AnnotationSection implements GraphSection {

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        if (summary == null) return;
        final GraphAccumulator acc = ctx.getAccumulator();
        final String versionId = ctx.getVersionId();

        for (final ParsedClass pc : summary.getClasses()) {
            final String classFqn = pc.getFullyQualifiedName();
            final GraphNodeReference classRef = new GraphNodeReference("Class", "fqn", classFqn);
            // class annotations
            for (final ParsedAnnotation ann : safe(pc.getAnnotations())) {
                final GraphNodeReference annRef = ensureAnnotationNode(acc, versionId, classFqn, "Class", ann);
                acc.mergeRelationship("HAS_ANNOTATION", classRef, annRef, Collections.emptyMap(), ann.getLineNumber());
            }
            // field annotations
            for (final ParsedField pf : pc.getFields()) {
                final String fieldUid = classFqn + "#" + pf.getName();
                final GraphNodeReference fieldRef = new GraphNodeReference("Field", "uid", fieldUid);
                for (final ParsedAnnotation ann : safe(pf.getAnnotations())) {
                    final GraphNodeReference annRef = ensureAnnotationNode(acc, versionId, fieldUid, "Field", ann);
                    acc.mergeRelationship("HAS_ANNOTATION", fieldRef, annRef, Collections.emptyMap(), ann.getLineNumber());
                }
            }
            // method annotations
            for (final ParsedMethod pm : pc.getMethods()) {
                final String methodFqn = com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(pm.getMethodFqn());
                final GraphNodeReference methodRef = new GraphNodeReference("Method", "uid", com.example.cia.parser.graph.GraphUtil.methodUidForInternal(versionId, methodFqn));
                for (final ParsedAnnotation ann : safe(pm.getAnnotations())) {
                    final GraphNodeReference annRef = ensureAnnotationNode(acc, versionId, methodFqn, "Method", ann);
                    acc.mergeRelationship("HAS_ANNOTATION", methodRef, annRef, Collections.emptyMap(), ann.getLineNumber());
                }
            }
        }
    }

    private List<ParsedAnnotation> safe(final List<ParsedAnnotation> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private GraphNodeReference ensureAnnotationNode(final GraphAccumulator acc,
                                                    final String versionId,
                                                    final String ownerKey,
                                                    final String ownerKind,
                                                    final ParsedAnnotation ann) {
        final String typeName = (ann.getQualifiedName() != null && !ann.getQualifiedName().isEmpty())
                ? ann.getQualifiedName()
                : ann.getName();
        final String uid = new StringBuilder()
                .append(versionId).append("::")
                .append(ownerKey).append("::")
                .append(ownerKind).append("::")
                .append(typeName == null ? "" : typeName).append("::")
                .append(ann.getLineNumber() == null ? "" : ann.getLineNumber())
                .toString();
        final GraphNodeReference annRef = new GraphNodeReference("Annotation", "uid", uid);
        final Map<String, Object> props = new HashMap<>();
        props.put("uid", uid);
        props.put("name", ann.getName());
        if (ann.getQualifiedName() != null) props.put("qualifiedName", ann.getQualifiedName());
        props.put("ownerId", versionId);
        if (ann.getAttributes() != null && !ann.getAttributes().isEmpty()) {
            props.put("attributes", ann.getAttributes().toString());
        }
        if (ann.getLineNumber() != null) props.put("lineNumber", ann.getLineNumber());
        acc.mergeNode(annRef, props);
        return annRef;
    }
}



