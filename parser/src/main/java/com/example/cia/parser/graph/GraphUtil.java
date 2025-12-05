package com.example.cia.parser.graph;

import com.example.cia.parser.model.HttpServiceEndpoint;

public final class GraphUtil {
    private GraphUtil() {}

    public static String norm(final String fqn) {
        return com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(fqn);
    }

    public static String buildHttpServiceUid(final String versionId, final HttpServiceEndpoint endpoint) {
        final StringBuilder builder = new StringBuilder(versionId);
        builder.append("::");
        builder.append(endpoint.getSource().name()).append("::");
        if (endpoint.getHandlerMethod() != null) builder.append(norm(endpoint.getHandlerMethod()));
        builder.append("::");
        builder.append(endpoint.getUrlPattern() == null ? "" : endpoint.getUrlPattern());
        builder.append("::");
        builder.append(endpoint.getTradeCode() == null ? "" : endpoint.getTradeCode());
        builder.append("::");
        builder.append(endpoint.getResolution().name());
        return builder.toString();
    }

    public static String methodUid(final String ownerId, final String normalizedMethodFqn) {
        final String o = ownerId == null ? "" : ownerId;
        final String m = normalizedMethodFqn == null ? "" : normalizedMethodFqn;
        return o + "::" + m;
    }

    public static String methodUidForInternal(final String versionId, final String normalizedMethodFqn) {
        return methodUid(versionId, normalizedMethodFqn);
    }

    public static String methodUidForExternal(final String gav, final String normalizedMethodFqn) {
        return methodUid(gav, normalizedMethodFqn);
    }

    public static String sqlUid(final String ownerId, final String identifier) {
        final String o = ownerId == null ? "" : ownerId;
        final String id = identifier == null ? "" : identifier;
        return o + "::" + id;
    }

    public static String sqlUidForInternal(final String versionId, final String identifier) {
        return sqlUid(versionId, identifier);
    }

    public static String sqlUidForExternal(final String gav, final String identifier) {
        return sqlUid(gav, identifier);
    }
}
