package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight representation of a Java annotation discovered on a class, field, or method.
 */
public final class ParsedAnnotation {

    private final String name;                // simple name, e.g. GetMapping
    private final String qualifiedName;       // optional FQN when resolvable
    private final Map<String, List<String>> attributes; // flattened attribute values
    private final Integer lineNumber;         // source line, if available

    private ParsedAnnotation(final Builder b) {
        this.name = b.name;
        this.qualifiedName = b.qualifiedName;
        final Map<String, List<String>> copy = new LinkedHashMap<>();
        for (final Map.Entry<String, List<String>> e : b.attributes.entrySet()) {
            copy.put(e.getKey(), Collections.unmodifiableList(new ArrayList<>(e.getValue())));
        }
        this.attributes = Collections.unmodifiableMap(copy);
        this.lineNumber = b.lineNumber;
    }

    public String getName() {
        return name;
    }

    public String getQualifiedName() {
        return qualifiedName;
    }

    public Map<String, List<String>> getAttributes() {
        return attributes;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public static final class Builder {
        private String name;
        private String qualifiedName;
        private Map<String, List<String>> attributes = new LinkedHashMap<>();
        private Integer lineNumber;

        public Builder name(final String name) {
            this.name = name;
            return this;
        }

        public Builder qualifiedName(final String qualifiedName) {
            this.qualifiedName = qualifiedName;
            return this;
        }

        public Builder attribute(final String key, final List<String> values) {
            this.attributes.put(key, new ArrayList<>(values == null ? Collections.emptyList() : values));
            return this;
        }

        public Builder attributes(final Map<String, List<String>> attributes) {
            this.attributes.clear();
            if (attributes != null) {
                attributes.forEach((k, v) -> this.attributes.put(k,
                        new ArrayList<>(v == null ? Collections.emptyList() : v)));
            }
            return this;
        }

        public Builder lineNumber(final Integer lineNumber) {
            this.lineNumber = lineNumber;
            return this;
        }

        public ParsedAnnotation build() {
            return new ParsedAnnotation(this);
        }
    }
}
