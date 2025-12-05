package com.example.cia.parser.engine;

import com.example.cia.parser.engine.context.ClassContext;
import com.example.cia.parser.engine.context.FieldContext;
import com.example.cia.parser.engine.context.MethodContext;
import com.example.cia.parser.model.ParsedAnnotation;

/**
 * Interpret annotations into higher-level semantics (e.g., HTTP endpoints, trade codes).
 */
public interface AnnotationInterpreter {
    default void onClassAnnotation(ClassContext ctx, ParsedAnnotation ann, PluginSinks sinks) {}
    default void onFieldAnnotation(FieldContext ctx, ParsedAnnotation ann, PluginSinks sinks) {}
    default void onMethodAnnotation(MethodContext ctx, ParsedAnnotation ann, PluginSinks sinks) {}
}

