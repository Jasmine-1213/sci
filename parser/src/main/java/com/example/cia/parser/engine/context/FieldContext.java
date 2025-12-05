package com.example.cia.parser.engine.context;

import com.example.cia.parser.config.ParsingOptions;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;

/**
 * Context for interpreting field-level annotations.
 */
public final class FieldContext {
    private final CompilationUnit compilationUnit;
    private final ClassOrInterfaceDeclaration classDecl;
    private final FieldDeclaration fieldDecl;
    private final String classFqn;
    private final ParsingOptions options;
    private final JavaParser javaParser;

    public FieldContext(final CompilationUnit cu,
                        final ClassOrInterfaceDeclaration cls,
                        final FieldDeclaration fd,
                        final String classFqn,
                        final ParsingOptions options,
                        final JavaParser javaParser) {
        this.compilationUnit = cu;
        this.classDecl = cls;
        this.fieldDecl = fd;
        this.classFqn = classFqn;
        this.options = options;
        this.javaParser = javaParser;
    }

    public CompilationUnit getCompilationUnit() { return compilationUnit; }
    public ClassOrInterfaceDeclaration getClassDecl() { return classDecl; }
    public FieldDeclaration getFieldDecl() { return fieldDecl; }
    public String getClassFqn() { return classFqn; }
    public ParsingOptions getOptions() { return options; }
    public JavaParser getJavaParser() { return javaParser; }
}

