package com.example.cia.parser.engine.context;

import com.example.cia.parser.config.ParsingOptions;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;

/**
 * Context for analyzing a specific method and its calls.
 */
public final class MethodContext {
    private final CompilationUnit compilationUnit;
    private final ClassOrInterfaceDeclaration classDecl;
    private final MethodDeclaration methodDecl;
    private final String classFqn;
    private final String methodFqn;
    private final ParsingOptions options;
    private final JavaParser javaParser;

    public MethodContext(final CompilationUnit cu,
                         final ClassOrInterfaceDeclaration cls,
                         final MethodDeclaration md,
                         final String classFqn,
                         final String methodFqn,
                         final ParsingOptions options,
                         final JavaParser javaParser) {
        this.compilationUnit = cu;
        this.classDecl = cls;
        this.methodDecl = md;
        this.classFqn = classFqn;
        this.methodFqn = methodFqn;
        this.options = options;
        this.javaParser = javaParser;
    }

    public CompilationUnit getCompilationUnit() { return compilationUnit; }
    public ClassOrInterfaceDeclaration getClassDecl() { return classDecl; }
    public MethodDeclaration getMethodDecl() { return methodDecl; }
    public String getClassFqn() { return classFqn; }
    public String getMethodFqn() { return methodFqn; }
    public ParsingOptions getOptions() { return options; }
    public JavaParser getJavaParser() { return javaParser; }
}

