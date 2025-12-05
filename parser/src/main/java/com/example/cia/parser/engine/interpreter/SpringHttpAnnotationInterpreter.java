package com.example.cia.parser.engine.interpreter;

import com.example.cia.parser.engine.AnnotationInterpreter;
import com.example.cia.parser.engine.PluginSinks;
import com.example.cia.parser.engine.context.ClassContext;
import com.example.cia.parser.engine.context.FieldContext;
import com.example.cia.parser.engine.context.MethodContext;
import com.example.cia.parser.model.HttpServiceEndpoint;
import com.example.cia.parser.model.HttpServiceSource;
import com.example.cia.parser.util.FqnNormalizer;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.types.ResolvedType;

import java.util.*;

/**
 * Default interpreter for Spring MVC HTTP mapping annotations.
 */
public final class SpringHttpAnnotationInterpreter implements AnnotationInterpreter {

    private static final Set<String> HTTP_MAPPING_ANNOTATIONS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "RequestMapping", "GetMapping", "PostMapping", "PutMapping", "DeleteMapping", "PatchMapping", "ApiMapping")));

    private static final Map<String, String> SHORTCUT_HTTP_METHODS = createShortcutHttpMethods();

    private static Map<String, String> createShortcutHttpMethods() {
        final Map<String, String> shortcuts = new HashMap<>();
        shortcuts.put("ApiMapping", "POST");
        shortcuts.put("GetMapping", "GET");
        shortcuts.put("PostMapping", "POST");
        shortcuts.put("PutMapping", "PUT");
        shortcuts.put("DeleteMapping", "DELETE");
        shortcuts.put("PatchMapping", "PATCH");
        return Collections.unmodifiableMap(shortcuts);
    }

    @Override
    public void onMethodAnnotation(final MethodContext ctx, final com.example.cia.parser.model.ParsedAnnotation ann,
                                   final PluginSinks sinks) {
        // Only react to HTTP mapping annotations on methods
        if (ann == null || ann.getName() == null || !HTTP_MAPPING_ANNOTATIONS.contains(ann.getName())) {
            return;
        }
        final List<String> classPaths = resolveMappingPaths(ctx.getClassDecl().getAnnotations(), true);
        final List<String> classHttpMethods = resolveHttpMethods(ctx.getClassDecl().getAnnotations());
        final List<String> methodPaths = resolveMappingPaths(ctx.getMethodDecl().getAnnotations(), true);
        final List<String> methodHttpMethods = resolveHttpMethods(ctx.getMethodDecl().getAnnotations());
        final List<String> combinedPaths = combinePaths(classPaths, methodPaths);
        final List<String> httpMethods = normalizeHttpMethods(methodHttpMethods.isEmpty() ? classHttpMethods : methodHttpMethods);

        final String handlerClass = ctx.getClassFqn();
        final String methodFqn = com.example.cia.parser.util.FqnNormalizer.buildMethodFqn(handlerClass, ctx.getMethodDecl(), this::describeType);
        final Integer lineNumber = ctx.getMethodDecl().getBegin().map(p -> Integer.valueOf(p.line)).orElse(null);

        for (final String path : combinedPaths) {
            final String normalizedPath = (path == null || path.isEmpty()) ? "/" : path;
            final HttpServiceEndpoint endpoint = HttpServiceEndpoint.builder()
                    .handlerClass(handlerClass)
                    .handlerMethod(FqnNormalizer.normalizeMethodFqn(methodFqn))
                    .httpMethods(httpMethods)
                    .urlPattern(normalizedPath)
                    .tradeCode(detectTradeCode(normalizedPath))
                    .unifiedEntry(isUnifiedEntryPath(normalizedPath))
                    .lineNumber(lineNumber)
                    .source(HttpServiceSource.ANNOTATION)
                    .build();
            sinks.emitHttp(endpoint);
        }
    }

    @Override
    public void onClassAnnotation(final ClassContext ctx, final com.example.cia.parser.model.ParsedAnnotation ann,
                                  final PluginSinks sinks) {
        // For now, class-level annotations are consumed when handling method-level ones
    }

    @Override
    public void onFieldAnnotation(final FieldContext ctx, final com.example.cia.parser.model.ParsedAnnotation ann,
                                  final PluginSinks sinks) {
        // No-op for field level in this interpreter
    }

    private List<String> resolveMappingPaths(final NodeList<AnnotationExpr> annotations, final boolean allowDefault) {
        final LinkedHashSet<String> paths = new LinkedHashSet<>();
        for (final AnnotationExpr annotation : annotations) {
            final String name = simpleName(annotation);
            if (!HTTP_MAPPING_ANNOTATIONS.contains(name)) {
                continue;
            }
            if (annotation instanceof SingleMemberAnnotationExpr) {
                paths.addAll(extractStringValues(((SingleMemberAnnotationExpr) annotation).getMemberValue()));
            } else if (annotation instanceof NormalAnnotationExpr) {
                ((NormalAnnotationExpr) annotation).getPairs().forEach(pair -> {
                    final String key = pair.getNameAsString();
                    if ("value".equals(key) || "path".equals(key)) {
                        paths.addAll(extractStringValues(pair.getValue()));
                    }
                });
            }
        }
        if (paths.isEmpty() && allowDefault) {
            paths.add("");
        }
        return new ArrayList<>(paths);
    }

    private List<String> resolveHttpMethods(final NodeList<AnnotationExpr> annotations) {
        final LinkedHashSet<String> methods = new LinkedHashSet<>();
        for (final AnnotationExpr annotation : annotations) {
            final String name = simpleName(annotation);
            if (!HTTP_MAPPING_ANNOTATIONS.contains(name)) {
                continue;
            }
            if (SHORTCUT_HTTP_METHODS.containsKey(name)) {
                methods.add(SHORTCUT_HTTP_METHODS.get(name));
                continue;
            }
            if (annotation instanceof NormalAnnotationExpr) {
                ((NormalAnnotationExpr) annotation).getPairs().forEach(pair -> {
                    if ("method".equals(pair.getNameAsString())) {
                        methods.addAll(extractRequestMethods(pair.getValue()));
                    }
                });
            }
        }
        return new ArrayList<>(methods);
    }

    private List<String> normalizeHttpMethods(final List<String> httpMethods) {
        final LinkedHashSet<String> normalized = new LinkedHashSet<>();
        if (httpMethods == null || httpMethods.isEmpty()) {
            normalized.add("ANY");
            return new ArrayList<>(normalized);
        }
        httpMethods.forEach(m -> {
            if (m == null) return;
            final String t = m.trim().toUpperCase(Locale.ENGLISH);
            if (!t.isEmpty()) normalized.add(t);
        });
        if (normalized.isEmpty()) normalized.add("ANY");
        return new ArrayList<>(normalized);
    }

    private List<String> combinePaths(final List<String> classPaths, final List<String> methodPaths) {
        final List<String> basePaths = (classPaths == null || classPaths.isEmpty()) ? Collections.singletonList("") : classPaths;
        final List<String> nestedPaths = (methodPaths == null || methodPaths.isEmpty()) ? Collections.singletonList("") : methodPaths;
        final LinkedHashSet<String> results = new LinkedHashSet<>();
        for (final String base : basePaths) {
            for (final String nested : nestedPaths) {
                results.add(buildNormalizedPath(base, nested));
            }
        }
        return new ArrayList<>(results);
    }

    private String buildNormalizedPath(final String base, final String child) {
        final List<String> segments = new ArrayList<>();
        addPathSegments(segments, base);
        addPathSegments(segments, child);
        if (segments.isEmpty()) {
            return "/";
        }
        return "/" + String.join("/", segments);
    }

    private void addPathSegments(final List<String> segments, final String path) {
        if (path == null) return;
        String sanitized = path.trim();
        if (sanitized.isEmpty() || "/".equals(sanitized)) return;
        if (sanitized.startsWith("/")) sanitized = sanitized.substring(1);
        if (sanitized.endsWith("/")) sanitized = sanitized.substring(0, sanitized.length() - 1);
        if (sanitized.isEmpty()) return;
        Arrays.stream(sanitized.split("/")).filter(seg -> !seg.isEmpty()).forEach(segments::add);
    }

    private List<String> extractStringValues(final Expression expression) {
        final List<String> values = new ArrayList<>();
        if (expression instanceof StringLiteralExpr) {
            values.add(((StringLiteralExpr) expression).asString());
        } else if (expression instanceof ArrayInitializerExpr) {
            ((ArrayInitializerExpr) expression).getValues().forEach(v -> values.addAll(extractStringValues(v)));
        }
        return values;
    }

    private List<String> extractRequestMethods(final Expression expression) {
        final LinkedHashSet<String> methods = new LinkedHashSet<>();
        if (expression instanceof ArrayInitializerExpr) {
            ((ArrayInitializerExpr) expression).getValues().forEach(v -> methods.addAll(extractRequestMethods(v)));
        } else if (expression instanceof FieldAccessExpr) {
            methods.add(((FieldAccessExpr) expression).getNameAsString().toUpperCase(Locale.ENGLISH));
        } else if (expression instanceof NameExpr) {
            methods.add(((NameExpr) expression).getNameAsString().toUpperCase(Locale.ENGLISH));
        }
        return new ArrayList<>(methods);
    }

    private String simpleName(final AnnotationExpr annotation) {
        final String name = annotation.getNameAsString();
        final int lastDot = name.lastIndexOf('.');
        return lastDot < 0 ? name : name.substring(lastDot + 1);
    }

    private String detectTradeCode(final String urlPattern) {
        if (urlPattern == null) return null;
        final String[] segments = Arrays.stream(urlPattern.split("/")).filter(seg -> !seg.isEmpty()).toArray(String[]::new);
        if (segments.length == 0) return null;
        return segments[segments.length - 1];
    }

    private boolean isUnifiedEntryPath(final String urlPattern) {
        if (urlPattern == null) return false;
        for (final String segment : urlPattern.split("/")) {
            if (segment == null || segment.isEmpty()) continue;
            if ((segment.startsWith("{") && segment.endsWith("}")) || segment.contains("*")) return true;
        }
        return false;
    }


    private String describeType(final Type type) {
        try {
            final ResolvedType rt = type.resolve();
            return rt.describe();
        } catch (UnsolvedSymbolException | UnsupportedOperationException ex) {
            return type.asString();
        }
    }
}


