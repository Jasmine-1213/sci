package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 表示类中的字段信息。
 */
public final class ParsedField {

    private final String name;
    private final String declaringClass;
    private final String typeFqn;
    private final List<String> modifiers;
    private final String aliasName;
    private final List<ParsedAnnotation> annotations;

    private ParsedField(final Builder builder) {
        this.name = builder.name;
        this.declaringClass = builder.declaringClass;
        this.typeFqn = builder.typeFqn;
        this.modifiers = Collections.unmodifiableList(new ArrayList<>(builder.modifiers));
        this.aliasName = builder.aliasName;
        this.annotations = Collections.unmodifiableList(new ArrayList<>(builder.annotations));
    }

    public String getName() {
        return name;
    }

    public String getDeclaringClass() {
        return declaringClass;
    }

    public String getTypeFqn() {
        return typeFqn;
    }

    public List<String> getModifiers() {
        return modifiers;
    }

    public String getAliasName() {
        return aliasName;
    }

    public List<ParsedAnnotation> getAnnotations() {
        return annotations;
    }

    /**
     * Builder for {@link ParsedField}。
     */
    public static final class Builder {

        private String name;
        private String declaringClass;
        private String typeFqn;
        private List<String> modifiers = new ArrayList<>();
        private String aliasName;
        private List<ParsedAnnotation> annotations = new ArrayList<>();

        public Builder name(final String name) {
            this.name = name;
            return this;
        }

        public Builder declaringClass(final String declaringClass) {
            this.declaringClass = declaringClass;
            return this;
        }

        public Builder typeFqn(final String typeFqn) {
            this.typeFqn = typeFqn;
            return this;
        }

        public Builder modifiers(final List<String> modifiers) {
            this.modifiers = new ArrayList<>(modifiers);
            return this;
        }

        public Builder aliasName(final String aliasName) {
            this.aliasName = aliasName;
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

        public ParsedField build() {
            return new ParsedField(this);
        }
    }
}
