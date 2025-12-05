package com.example.cia.parser.engine.context;

import com.example.cia.parser.config.ParsingOptions;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;

/**
 * Context for interpreting class-level annotations.
 */
public final class ClassContext {
    private final CompilationUnit compilationUnit;
    private final ClassOrInterfaceDeclaration classDecl;
    private final String classFqn;
    private final ParsingOptions options;
    private final JavaParser javaParser;

    public ClassContext(final CompilationUnit cu,
                        final ClassOrInterfaceDeclaration cls,
                        final String classFqn,
                        final ParsingOptions options,
                        final JavaParser javaParser) {
        this.compilationUnit = cu;
        this.classDecl = cls;
        this.classFqn = classFqn;
        this.options = options;
        this.javaParser = javaParser;
    }

    public CompilationUnit getCompilationUnit() { return compilationUnit; }
    public ClassOrInterfaceDeclaration getClassDecl() { return classDecl; }
    public String getClassFqn() { return classFqn; }
    public ParsingOptions getOptions() { return options; }
    public JavaParser getJavaParser() { return javaParser; }
}

