package com.example.cia.parser.engine;

import com.example.cia.parser.engine.context.MethodContext;
import com.github.javaparser.ast.expr.MethodCallExpr;

/**
 * Analyze a single MethodCallExpr within the current method and optionally emit facts.
 */
public interface MethodCallAnalyzer {
    boolean supports(MethodContext ctx, MethodCallExpr call);
    void analyze(MethodContext ctx, MethodCallExpr call, PluginSinks sinks);
}

