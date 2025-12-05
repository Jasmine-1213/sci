package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Representation of a parsed Java class or interface including fields and methods.
 */
public final class ParsedClass {

    private final String fullyQualifiedName;
    private final String packageName;
    private final List<String> modifiers;
    private final boolean interfaceType;
    private final List<ParsedField> fields;
    private final List<ParsedMethod> methods;
    private final List<ParsedAnnotation> annotations;

    private ParsedClass(final Builder builder) {
        this.fullyQualifiedName = builder.fullyQualifiedName;
        this.packageName = builder.packageName;
        this.modifiers = Collections.unmodifiableList(new ArrayList<>(builder.modifiers));
        this.interfaceType = builder.interfaceType;
        this.fields = Collections.unmodifiableList(new ArrayList<>(builder.fields));
        this.methods = Collections.unmodifiableList(new ArrayList<>(builder.methods));
        this.annotations = Collections.unmodifiableList(new ArrayList<>(builder.annotations));
    }

    public String getFullyQualifiedName() {
        return fullyQualifiedName;
    }

    public String getPackageName() {
        return packageName;
    }

    public List<String> getModifiers() {
        return modifiers;
    }

    public boolean isInterfaceType() {
        return interfaceType;
    }

    public List<ParsedField> getFields() {
        return fields;
    }

    public List<ParsedMethod> getMethods() {
        return methods;
    }

    public List<ParsedAnnotation> getAnnotations() {
        return annotations;
    }

    /**
     * Builder for {@link ParsedClass} instances.
     */
    public static final class Builder {

        private String fullyQualifiedName;
        private String packageName;
        private List<String> modifiers = new ArrayList<>();
        private boolean interfaceType;
        private List<ParsedField> fields = new ArrayList<>();
        private List<ParsedMethod> methods = new ArrayList<>();
        private List<ParsedAnnotation> annotations = new ArrayList<>();

        public Builder fullyQualifiedName(final String fullyQualifiedName) {
            this.fullyQualifiedName = fullyQualifiedName;
            return this;
        }

        public Builder packageName(final String packageName) {
            this.packageName = packageName;
            return this;
        }

        public Builder modifiers(final List<String> modifiers) {
            this.modifiers = new ArrayList<>(modifiers);
            return this;
        }

        public Builder interfaceType(final boolean interfaceType) {
            this.interfaceType = interfaceType;
            return this;
        }

        public Builder addField(final ParsedField field) {
            this.fields.add(field);
            return this;
        }

        public Builder fields(final List<ParsedField> fields) {
            this.fields = new ArrayList<>(fields);
            return this;
        }

        public Builder addMethod(final ParsedMethod method) {
            this.methods.add(method);
            return this;
        }

        public Builder methods(final List<ParsedMethod> methods) {
            this.methods = new ArrayList<>(methods);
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

        public ParsedClass build() {
            return new ParsedClass(this);
        }
    }
}
