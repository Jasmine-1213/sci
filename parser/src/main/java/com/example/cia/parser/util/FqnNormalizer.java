package com.example.cia.parser.util;

/**
 * 统一规范化方法 FQN，避免因为空格/格式差异导致的重复节点与匹配失败。
 * 形如：com.example.Class#method(java.lang.String, java.lang.Integer)
 * 规范化策略（最小闭环）：
 * - 去除首尾空白；
 * - 仅对参数列表部分：去除逗号两侧空格，并移除多余空白；
 * - 头部（类#方法）去掉所有空白（通常不应存在空白）。
 */
public final class FqnNormalizer {

    private FqnNormalizer() {}

    /**
     * 规范化方法 FQN 字符串。
     */
    public static String normalizeMethodFqn(final String fqn) {
        if (fqn == null) return "";
        String s = fqn.trim();
        final int l = s.indexOf('(');
        final int r = s.lastIndexOf(')');
        if (l > 0 && r > l) {
            String head = s.substring(0, l);
            String params = s.substring(l + 1, r);
            head = head.replaceAll("\\s+", "");
            params = params.replaceAll("\\s*,\\s*", ",");
            params = params.replaceAll("\\s+", "");
            s = head + "(" + params + ")";
            if (r + 1 < fqn.length()) {
                s = s + fqn.substring(r + 1).trim();
            }
        } else {
            s = s.replaceAll("\\s+", "");
        }
        return s;
    }

    /**
     * Build a method FQN string from declaring class and JavaParser MethodDeclaration.
     * Only assembles the signature; it does not perform normalization.
     */
    public static String buildMethodFqn(final String declaringClass,
                                        final com.github.javaparser.ast.body.MethodDeclaration methodDeclaration,
                                        final java.util.function.Function<com.github.javaparser.ast.type.Type, String> typeDescriber) {
        final StringBuilder sb = new StringBuilder();
        sb.append(declaringClass).append('#').append(methodDeclaration.getNameAsString()).append('(');
        for (int i = 0; i < methodDeclaration.getParameters().size(); i++) {
            final String t = typeDescriber.apply(methodDeclaration.getParameter(i).getType());
            sb.append(t);
            if (i < methodDeclaration.getParameters().size() - 1) sb.append(',');
        }
        sb.append(')');
        return sb.toString();
    }
}
