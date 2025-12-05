package com.example.cia.parser.bytecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BytecodeMethodInfo {

    private final String methodFqn;
    private final String returnType;
    private final List<String> parameterTypes;
    private final List<String> modifiers;
    private final List<String> outgoingCalls;
    private final List<BytecodeAnnotationInfo> annotations;

    public BytecodeMethodInfo(final String methodFqn, final String returnType,
                              final List<String> parameterTypes, final List<String> modifiers,
                              final List<String> outgoingCalls) {
        this(methodFqn, returnType, parameterTypes, modifiers, outgoingCalls, java.util.Collections.emptyList());
    }

    public BytecodeMethodInfo(final String methodFqn, final String returnType,
                              final List<String> parameterTypes, final List<String> modifiers,
                              final List<String> outgoingCalls,
                              final List<BytecodeAnnotationInfo> annotations) {
        this.methodFqn = methodFqn;
        this.returnType = returnType;
        this.parameterTypes = new ArrayList<>(parameterTypes);
        this.modifiers = new ArrayList<>(modifiers);
        this.outgoingCalls = new ArrayList<>(outgoingCalls);
        this.annotations = new ArrayList<>(annotations == null ? java.util.Collections.emptyList() : annotations);
    }

    public String getMethodFqn() { return methodFqn; }
    public String getReturnType() { return returnType; }
    public List<String> getParameterTypes() { return Collections.unmodifiableList(parameterTypes); }
    public List<String> getModifiers() { return Collections.unmodifiableList(modifiers); }
    public List<String> getOutgoingCalls() { return Collections.unmodifiableList(outgoingCalls); }
    public List<BytecodeAnnotationInfo> getAnnotations() { return java.util.Collections.unmodifiableList(annotations); }
}