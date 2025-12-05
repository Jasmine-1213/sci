package com.example.cia.parser.bytecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BytecodeFieldInfo {

    private final String name;
    private final String declaringClass;
    private final String typeFqn;
    private final List<String> modifiers;
    // 可能来自注解（如 @JsonProperty/@JSONField/@SerializedName/@Column 等），用于序列化/持久化时的字段别名
    private final String aliasName;

    public BytecodeFieldInfo(final String name, final String declaringClass, final String typeFqn, final List<String> modifiers) {
        this(name, declaringClass, typeFqn, modifiers, null);
    }

    public BytecodeFieldInfo(final String name, final String declaringClass, final String typeFqn,
                              final List<String> modifiers, final String aliasName) {
        this.name = name;
        this.declaringClass = declaringClass;
        this.typeFqn = typeFqn;
        this.modifiers = modifiers == null ? Collections.emptyList() : new ArrayList<>(modifiers);
        this.aliasName = aliasName;
    }

    public String getName() { return name; }
    public String getDeclaringClass() { return declaringClass; }
    public String getTypeFqn() { return typeFqn; }
    public List<String> getModifiers() { return Collections.unmodifiableList(modifiers); }
    public String getAliasName() { return aliasName; }
}
