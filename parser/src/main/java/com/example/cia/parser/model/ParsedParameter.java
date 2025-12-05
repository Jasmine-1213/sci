package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 表示方法参数信息。
 */
public final class ParsedParameter {

    private final String name;
    private final String methodFqn;
    private final String typeFqn;
    private final int position;
    private final List<String> modifiers;

    private ParsedParameter(final Builder builder) {
        this.name = builder.name;
        this.methodFqn = builder.methodFqn;
        this.typeFqn = builder.typeFqn;
        this.position = builder.position;
        this.modifiers = Collections.unmodifiableList(new ArrayList<>(builder.modifiers));
    }

    public String getName() {
        return name;
    }

    public String getMethodFqn() {
        return methodFqn;
    }

    public String getTypeFqn() {
        return typeFqn;
    }

    public int getPosition() {
        return position;
    }

    public List<String> getModifiers() {
        return modifiers;
    }

    /**
     * Builder for {@link ParsedParameter}。
     */
    public static final class Builder {

        private String name;
        private String methodFqn;
        private String typeFqn;
        private int position;
        private List<String> modifiers = new ArrayList<>();

        public Builder name(final String name) {
            this.name = name;
            return this;
        }

        public Builder methodFqn(final String methodFqn) {
            this.methodFqn = methodFqn;
            return this;
        }

        public Builder typeFqn(final String typeFqn) {
            this.typeFqn = typeFqn;
            return this;
        }

        public Builder position(final int position) {
            this.position = position;
            return this;
        }

        public Builder modifiers(final List<String> modifiers) {
            this.modifiers = new ArrayList<>(modifiers);
            return this;
        }

        public ParsedParameter build() {
            return new ParsedParameter(this);
        }
    }
}
