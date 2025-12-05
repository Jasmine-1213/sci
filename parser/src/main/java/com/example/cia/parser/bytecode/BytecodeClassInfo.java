package com.example.cia.parser.bytecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BytecodeClassInfo {

    private final String classFqn;
    private final List<BytecodeMethodInfo> methods;
    private final List<BytecodeFieldInfo> fields;
    private final List<BytecodeAnnotationInfo> annotations;

    public BytecodeClassInfo(final String classFqn, final List<BytecodeMethodInfo> methods,
            final List<BytecodeFieldInfo> fields) {
        this(classFqn, methods, fields, java.util.Collections.emptyList());
    }

    public BytecodeClassInfo(final String classFqn, final List<BytecodeMethodInfo> methods,
            final List<BytecodeFieldInfo> fields, final List<BytecodeAnnotationInfo> annotations) {
        this.classFqn = classFqn;
        this.methods = new ArrayList<>(methods);
        this.fields = new ArrayList<>(fields == null ? java.util.Collections.emptyList() : fields);
        this.annotations = new ArrayList<>(annotations == null ? java.util.Collections.emptyList() : annotations);
    }

    public String getClassFqn() {
        return classFqn;
    }

    public List<BytecodeMethodInfo> getMethods() {
        return Collections.unmodifiableList(methods);
    }

    public List<BytecodeFieldInfo> getFields() {
        return java.util.Collections.unmodifiableList(fields);
    }

    public List<BytecodeAnnotationInfo> getAnnotations() {
        return java.util.Collections.unmodifiableList(annotations);
    }
}