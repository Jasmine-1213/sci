package com.example.cia.parser.bytecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight representation of an annotation discovered via ASM on classes or methods.
 */
public final class BytecodeAnnotationInfo {

    private final String name; // simple name
    private final String qualifiedName; // dotted qualified name
    private final Map<String, List<String>> attributes;

    public BytecodeAnnotationInfo(final String name, final String qualifiedName,
                                  final Map<String, List<String>> attributes) {
        this.name = name;
        this.qualifiedName = qualifiedName;
        final Map<String, List<String>> copy = new LinkedHashMap<>();
        if (attributes != null) {
            attributes.forEach((k, v) -> copy.put(k, new ArrayList<>(v == null ? Collections.emptyList() : v)));
        }
        this.attributes = Collections.unmodifiableMap(copy);
    }

    public String getName() { return name; }
    public String getQualifiedName() { return qualifiedName; }
    public Map<String, List<String>> getAttributes() { return attributes; }
}