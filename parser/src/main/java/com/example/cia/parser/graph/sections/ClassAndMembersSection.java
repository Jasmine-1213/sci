package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.GraphUtil;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedField;
import com.example.cia.parser.model.ParsedMethod;
import com.example.cia.parser.model.ParsedParameter;
import com.example.cia.parser.model.ParsingSummary;

import java.util.*;

public final class ClassAndMembersSection implements GraphSection {

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        final GraphAccumulator acc = ctx.getAccumulator();
        final String versionId = ctx.getVersionId();
        final String moduleName = ctx.getModuleName();
        final GraphNodeReference versionRef = ctx.getVersionRef();
        final GraphNodeReference moduleRef = ctx.getModuleRef();

        for (final ParsedClass parsedClass : summary.getClasses()) {
            final GraphNodeReference classRef = mergeClass(versionId, moduleName, parsedClass, acc, versionRef, moduleRef);
            for (final ParsedField field : parsedClass.getFields()) {
                mergeField(versionId, moduleName, parsedClass, field, acc, classRef);
            }
            for (final ParsedMethod method : parsedClass.getMethods()) {
                final GraphNodeReference methodRef = mergeMethod(versionId, moduleName, parsedClass, method, acc, classRef, versionRef, moduleRef);
                for (final ParsedParameter parameter : method.getParameters()) {
                    mergeParameter(versionId, moduleName, method, parameter, acc, methodRef);
                }
            }
        }
    }

    private GraphNodeReference mergeClass(final String versionId, final String moduleName,
                                          final ParsedClass parsedClass, final GraphAccumulator acc,
                                          final GraphNodeReference versionRef, final GraphNodeReference moduleRef) {
        final String classFqn = parsedClass.getFullyQualifiedName();
        final GraphNodeReference classRef = new GraphNodeReference("Class", "fqn", classFqn);
        final Map<String, Object> props = new HashMap<>();
        props.put("fqn", classFqn);
        props.put("packageName", parsedClass.getPackageName());
        props.put("ownerId", versionId);
        props.put("module", moduleName);
        props.put("modifiers", new ArrayList<>(parsedClass.getModifiers()));
        props.put("isInterface", parsedClass.isInterfaceType());
        acc.mergeNode(classRef, props);
        acc.mergeRelationship("HAS_CLASS", versionRef, classRef,
                moduleName == null ? Collections.emptyMap() : Collections.singletonMap("module", moduleName), null);
        if (moduleRef != null) acc.mergeRelationship("HAS_CLASS", moduleRef, classRef, Collections.emptyMap(), null);
        return classRef;
    }

    private GraphNodeReference mergeMethod(final String versionId, final String moduleName,
                                           final ParsedClass parsedClass, final ParsedMethod method,
                                           final GraphAccumulator acc,
                                           final GraphNodeReference classRef,
                                           final GraphNodeReference versionRef,
                                           final GraphNodeReference moduleRef) {
        final GraphNodeReference methodRef = new GraphNodeReference("Method", "uid", GraphUtil.methodUidForInternal(versionId, GraphUtil.norm(method.getMethodFqn())));
        final Map<String, Object> props = new HashMap<>();
        props.put("fqn", GraphUtil.norm(method.getMethodFqn()));
        props.put("name", method.getName());
        props.put("declaringClass", method.getDeclaringClass());
        props.put("signature", method.getSignature());
        props.put("returnType", method.getReturnType());
        props.put("modifiers", new ArrayList<>(method.getModifiers()));
        props.put("startLine", method.getStartLine());
        props.put("endLine", method.getEndLine());
        props.put("ownerId", versionId);
        props.put("module", moduleName);
        acc.mergeNode(methodRef, props);
        acc.mergeRelationship("DECLARES_METHOD", classRef, methodRef,
                moduleName == null ? Collections.emptyMap() : Collections.singletonMap("module", moduleName), null);
        return methodRef;
    }

    private void mergeField(final String versionId, final String moduleName, final ParsedClass parsedClass,
                            final ParsedField field, final GraphAccumulator acc, final GraphNodeReference classRef) {
        final String uid = parsedClass.getFullyQualifiedName() + "#" + field.getName();
        final GraphNodeReference ref = new GraphNodeReference("Field", "uid", uid);
        final Map<String, Object> props = new HashMap<>();
        props.put("uid", uid);
        props.put("name", field.getName());
        props.put("declaringClass", field.getDeclaringClass());
        props.put("type", field.getTypeFqn());
        props.put("modifiers", new ArrayList<>(field.getModifiers()));
        props.put("aliasName", field.getAliasName());
        props.put("ownerId", versionId);
        props.put("module", moduleName);
        acc.mergeNode(ref, props);
        acc.mergeRelationship("DECLARES_FIELD", classRef, ref, Collections.emptyMap(), null);
    }

    private void mergeParameter(final String versionId, final String moduleName, final ParsedMethod method,
                                final ParsedParameter parameter, final GraphAccumulator acc,
                                final GraphNodeReference methodRef) {
        final String uid = GraphUtil.norm(method.getMethodFqn()) + "#arg" + parameter.getPosition();
        final GraphNodeReference ref = new GraphNodeReference("MethodParameter", "uid", uid);
        final Map<String, Object> props = new HashMap<>();
        props.put("uid", uid);
        props.put("name", parameter.getName());
        props.put("position", parameter.getPosition());
        props.put("methodFqn", GraphUtil.norm(parameter.getMethodFqn()));
        props.put("typeFqn", parameter.getTypeFqn());
        props.put("modifiers", new ArrayList<>(parameter.getModifiers()));
        props.put("ownerId", versionId);
        props.put("module", moduleName);
        acc.mergeNode(ref, props);
        final Map<String, Object> relProps = new HashMap<>();
        relProps.put("position", parameter.getPosition());
        acc.mergeRelationship("HAS_PARAMETER", methodRef, ref, relProps, null);
    }
}



