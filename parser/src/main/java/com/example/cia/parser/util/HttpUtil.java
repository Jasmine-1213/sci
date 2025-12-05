package com.example.cia.parser.util;

import java.util.ArrayList;
import java.util.List;

public final class HttpUtil {
    private HttpUtil() {}

    public static String firstOf(final List<String> list) {
        return (list == null || list.isEmpty()) ? null : list.get(0);
    }

    public static String combinePaths(final String a, final String b) {
        final String p1 = normalizePath(a);
        final String p2 = normalizePath(b);
        if (p1 == null) return p2;
        if (p2 == null) return p1;
        if (p1.endsWith("/") && p2.startsWith("/")) return p1.substring(0, p1.length() - 1) + p2;
        if (!p1.endsWith("/") && !p2.startsWith("/")) return p1 + "/" + p2;
        return p1 + p2;
    }

    public static String normalizePath(final String p) {
        if (p == null || p.isEmpty()) return null;
        String s = p.trim();
        if (!s.startsWith("/")) s = "/" + s;
        return s.replaceAll("//+", "/");
    }

    public static String concatUrl(final String base, final String path) {
        if (base == null) return null;
        if (path == null) return base;
        if (base.endsWith("/") && path.startsWith("/")) return base.substring(0, base.length() - 1) + path;
        if (!base.endsWith("/") && !path.startsWith("/")) return base + "/" + path;
        return base + path;
    }
}
