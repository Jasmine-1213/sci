package com.example.cia.parser.graph.bytecode.sql;

import com.example.cia.parser.bytecode.BytecodeClassInfo;
import com.example.cia.parser.bytecode.BytecodeMethodInfo;
import com.example.cia.parser.model.ParsingSummary;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Context for a specific external bytecode method under analysis.
 */
public final class BytecodeMethodContext {

    private final Path jarPath;
    private final String gav;
    private final ParsingSummary summary;
    private final BytecodeClassInfo classInfo;
    private final BytecodeMethodInfo methodInfo;

    public BytecodeMethodContext(final Path jarPath,
                                 final String gav,
                                 final ParsingSummary summary,
                                 final BytecodeClassInfo classInfo,
                                 final BytecodeMethodInfo methodInfo) {
        this.jarPath = Objects.requireNonNull(jarPath, "jarPath");
        this.gav = Objects.requireNonNull(gav, "gav");
        this.summary = Objects.requireNonNull(summary, "summary");
        this.classInfo = Objects.requireNonNull(classInfo, "classInfo");
        this.methodInfo = Objects.requireNonNull(methodInfo, "methodInfo");
    }

    public Path getJarPath() { return jarPath; }
    public String getGav() { return gav; }
    public ParsingSummary getSummary() { return summary; }
    public BytecodeClassInfo getClassInfo() { return classInfo; }
    public BytecodeMethodInfo getMethodInfo() { return methodInfo; }
}

