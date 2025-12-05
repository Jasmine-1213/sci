package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 表示方法的结构信息、签名、参数和调用等。
 */
public final class ParsedMethod {

    private final String methodFqn;
    private final String name;
    private final String declaringClass;
    private final String signature;
    private final String returnType;
    private final List<String> modifiers;
    private final int startLine;
    private final int endLine;
    private final List<ParsedParameter> parameters;
    private final List<MethodCall> outgoingCalls;
    private final List<ParsedAnnotation> annotations;

    private ParsedMethod(final Builder builder) {
        this.methodFqn = builder.methodFqn;
        this.name = builder.name;
        this.declaringClass = builder.declaringClass;
        this.signature = builder.signature;
        this.returnType = builder.returnType;
        this.modifiers = Collections.unmodifiableList(new ArrayList<>(builder.modifiers));
        this.startLine = builder.startLine;
        this.endLine = builder.endLine;
        this.parameters = Collections.unmodifiableList(new ArrayList<>(builder.parameters));
        this.outgoingCalls = Collections.unmodifiableList(new ArrayList<>(builder.outgoingCalls));
        this.annotations = Collections.unmodifiableList(new ArrayList<>(builder.annotations));
    }

    public String getMethodFqn() {
        return methodFqn;
    }

    public String getName() {
        return name;
    }

    public String getDeclaringClass() {
        return declaringClass;
    }

    public String getSignature() {
        return signature;
    }

    public String getReturnType() {
        return returnType;
    }

    public List<String> getModifiers() {
        return modifiers;
    }

    public int getStartLine() {
        return startLine;
    }

    public int getEndLine() {
        return endLine;
    }

    public List<ParsedParameter> getParameters() {
        return parameters;
    }

    public List<MethodCall> getOutgoingCalls() {
        return outgoingCalls;
    }

    public List<ParsedAnnotation> getAnnotations() {
        return annotations;
    }

    /**
     * {@link ParsedMethod} 的构建器。
     */
    public static final class Builder {

        private String methodFqn;
        private String name;
        private String declaringClass;
        private String signature;
        private String returnType;
        private List<String> modifiers = new ArrayList<>();
        private int startLine = -1;
        private int endLine = -1;
        private List<ParsedParameter> parameters = new ArrayList<>();
        private List<MethodCall> outgoingCalls = new ArrayList<>();
        private List<ParsedAnnotation> annotations = new ArrayList<>();

        public Builder methodFqn(final String methodFqn) {
            this.methodFqn = methodFqn;
            return this;
        }

        public Builder name(final String name) {
            this.name = name;
            return this;
        }

        public Builder declaringClass(final String declaringClass) {
            this.declaringClass = declaringClass;
            return this;
        }

        public Builder signature(final String signature) {
            this.signature = signature;
            return this;
        }

        public Builder returnType(final String returnType) {
            this.returnType = returnType;
            return this;
        }

        public Builder modifiers(final List<String> modifiers) {
            this.modifiers = new ArrayList<>(modifiers);
            return this;
        }

        public Builder startLine(final int startLine) {
            this.startLine = startLine;
            return this;
        }

        public Builder endLine(final int endLine) {
            this.endLine = endLine;
            return this;
        }

        public Builder addParameter(final ParsedParameter parameter) {
            this.parameters.add(parameter);
            return this;
        }

        public Builder parameters(final List<ParsedParameter> parameters) {
            this.parameters = new ArrayList<>(parameters);
            return this;
        }

        public Builder addOutgoingCall(final MethodCall call) {
            this.outgoingCalls.add(call);
            return this;
        }

        public Builder outgoingCalls(final List<MethodCall> calls) {
            this.outgoingCalls = new ArrayList<>(calls);
            return this;
        }

        public Builder addAnnotation(final ParsedAnnotation annotation) {
            this.annotations.add(annotation);
            return this;
        }

        public Builder annotations(final List<ParsedAnnotation> annotations) {
            this.annotations = new ArrayList<>(annotations);
            return this;
        }

        public ParsedMethod build() {
            return new ParsedMethod(this);
        }
    }
}
