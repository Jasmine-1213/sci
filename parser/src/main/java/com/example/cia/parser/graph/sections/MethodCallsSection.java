package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.BytecodeGavResolver;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.GraphUtil;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.*;

import java.util.*;
import com.example.cia.parser.bytecode.BytecodeAnnotationInfo;
import com.example.cia.parser.bytecode.BytecodeClassInfo;
import com.example.cia.parser.bytecode.BytecodeMethodInfo;
import com.example.cia.parser.bytecode.ExternalBytecodeScanner;

/**
 * Build method call edges from AST, with namespaced JDK owner handling
 * and Feign RPC enrichment.
 */
public final class MethodCallsSection implements GraphSection {
    // Find Feign-like annotation by known names (qualified + simple)
    private BytecodeAnnotationInfo findFeignAnnotation(final java.util.List<BytecodeAnnotationInfo> anns) {
        final String[] QUALIFIED = new String[] {
                "org.springframework.cloud.openfeign.FeignClient",
                "com.abchina.air.accm.annotation.ApiClient"
        };
        final String[] SIMPLE = new String[] { "FeignClient", "ApiClient" };
        return findBytecodeAnnotation(anns, QUALIFIED, SIMPLE);
    }

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        final GraphAccumulator acc = ctx.getAccumulator();
        final Set<String> internalMethods = new LinkedHashSet<>();
        for (final ParsedClass pc0 : summary.getClasses()) {
            for (final ParsedMethod pm0 : pc0.getMethods()) {
                internalMethods.add(GraphUtil.norm(pm0.getMethodFqn()));
            }
        }
        for (final ParsedClass pc : summary.getClasses()) {
            for (final ParsedMethod pm : pc.getMethods()) {
                final GraphNodeReference srcRef = new GraphNodeReference(
                        "Method",
                        "uid",
                        GraphUtil.methodUidForInternal(ctx.getVersionId(), GraphUtil.norm(pm.getMethodFqn())));
                for (final MethodCall call : pm.getOutgoingCalls()) {
                    final String tgt = GraphUtil.norm(call.getTargetMethod());
                    String owner = ctx.getVersionId();
                    final int hash = tgt.indexOf('#');
                    final String cls = (hash > 0) ? tgt.substring(0, hash) : null;
                    if (cls != null && BytecodeGavResolver.isJdkClassFqn(cls)) {
                        /* AST-side JDK: namespace ownerId under version */
                        owner = ctx.getVersionId() + "::JDK";
                    } else if (cls != null && !internalMethods.contains(tgt)) {
                        final String gav = BytecodeGavResolver.resolveGavForClassFqn(
                                summary.getModuleName(), cls, summary.getModuleDependencies()); 
                        if (gav != null && !gav.isEmpty())
                            owner = gav;
                    }
                    // TODO 在内部方法中的早晚会被覆盖到
                    final String tgtUid = GraphUtil.methodUid(owner, tgt);
                    final GraphNodeReference tgtRef = new GraphNodeReference("Method", "uid", tgtUid);
                    final Map<String, Object> tgtProps = new HashMap<>();
                    tgtProps.put("fqn", tgt);
                    tgtProps.put("ownerId", owner);
                    if (owner.equals(ctx.getVersionId()))
                        tgtProps.put("module", summary.getModuleName());
                    acc.mergeNode(tgtRef, tgtProps);

                    final Map<String, Object> relProps = new HashMap<>();
                    relProps.put("source", call.getCallType().name());
                    if (call.getCallType() == CallType.HEURISTIC)
                        relProps.put("resolution", "HEURISTIC");
                    acc.mergeRelationship("RESOLVED_CALLS", srcRef, tgtRef, relProps,
                            call.getLineNumber() >= 0 ? call.getLineNumber() : null);

                    // Link external method to its component version (only when owner is pure GAV)
                    if (owner != null && !owner.equals(ctx.getVersionId()) && owner.indexOf("::") < 0) {
                        final GraphNodeReference verRef = new GraphNodeReference("ComponentVersion", "gav", owner);
                        acc.mergeRelationship("BELONGS_TO", tgtRef, verRef, Collections.emptyMap(), null);
                    }

                    // Feign RPC enrichment: CALLS_RPC and MAPS_TO_RPC
                    try {
                        maybeEmitFeignRpc(summary, ctx, srcRef, tgtRef, tgt, call);
                    } catch (Throwable ignore) {
                    }
                }
            }
        }
    }

    // TODO 这一段简直就是乱写，待重�?
    private void maybeEmitFeignRpc(final ParsingSummary summary,
            final GraphBuildContext ctx,
            final GraphNodeReference srcRef,
            final GraphNodeReference tgtRef,
            final String tgtMethodFqn,
            final MethodCall call) {
        final FeignMetadata astMeta = resolveFeignMetadataFromAst(summary, tgtMethodFqn).orElse(null);
        final FeignMetadata meta = (astMeta != null) ? astMeta
                : resolveFeignMetadataFromBytecode(summary, tgtMethodFqn);
        if (meta == null || !meta.isFeign)
            return;
        // decide ownerId for RPC (internal version or external GAV)
        String owner = ctx.getVersionId();
        final String cls = beforeHash(tgtMethodFqn);
        if (cls != null && !BytecodeGavResolver.isJdkClassFqn(cls)) {
            final String gav = BytecodeGavResolver.resolveGavForClassFqn(summary.getModuleName(), cls,
                    summary.getModuleDependencies());
            if (gav != null && !gav.isEmpty())
                owner = gav;
        }
        final String rpcUid = owner + "::rpc::" + GraphUtil.norm(tgtMethodFqn);
        final GraphNodeReference rpcRef = new GraphNodeReference("RpcService", "uid", rpcUid);
        final Map<String, Object> svcProps = new HashMap<>();
        svcProps.put("uid", rpcUid);
        svcProps.put("feignInterface", meta.feignInterface);
        svcProps.put("feignMethodFqn", GraphUtil.norm(tgtMethodFqn));
        if (meta.serviceName != null)
            svcProps.put("serviceName", meta.serviceName);
        if (meta.baseUrl != null)
            svcProps.put("baseUrl", meta.baseUrl);
        if (meta.path != null)
            svcProps.put("path", meta.path);
        if (meta.url != null)
            svcProps.put("url", meta.url);
        if (!meta.httpMethods.isEmpty())
            svcProps.put("httpMethods", new ArrayList<>(meta.httpMethods));
        svcProps.put("ownerId", owner);
        if (owner.equals(ctx.getVersionId()))
            svcProps.put("module", summary.getModuleName());
        ctx.getAccumulator().mergeNode(rpcRef, svcProps);

        final Map<String, Object> crProps = new HashMap<>();
        crProps.put("source", call.getCallType().name());
        ctx.getAccumulator().mergeRelationship("CALLS_RPC", srcRef, rpcRef, crProps,
                call.getLineNumber() >= 0 ? call.getLineNumber() : null);
        ctx.getAccumulator().mergeRelationship("MAPS_TO_RPC", tgtRef, rpcRef,
                Collections.singletonMap("source", "FEIGN"), null);
    }

    // ---- AST metadata helpers ----
    private Optional<FeignMetadata> resolveFeignMetadataFromAst(final ParsingSummary summary, final String methodFqn) {
        final String norm = GraphUtil.norm(methodFqn);
        for (final ParsedClass pc : summary.getClasses()) {
            for (final ParsedMethod pm : pc.getMethods()) {
                if (GraphUtil.norm(pm.getMethodFqn()).equals(norm)) {
                    final ParsedAnnotation feign = findAnnotation(pc.getAnnotations(), "FeignClient");
                    if (feign == null)
                        return Optional.empty();
                    final FeignMetadata meta = new FeignMetadata();
                    meta.isFeign = true;
                    meta.feignInterface = pc.getFullyQualifiedName();
                    meta.serviceName = firstAttr(feign, "name");
                    if (meta.serviceName == null)
                        meta.serviceName = firstAttr(feign, "value");
                    meta.baseUrl = firstAttr(feign, "url");
                    final String basePath = firstAttr(feign, "path");
                    final List<String> clsPaths = collectAstPaths(pc.getAnnotations());
                    final List<String> mtdPaths = collectAstPaths(pm.getAnnotations());
                    meta.httpMethods.addAll(collectAstHttpMethods(pm.getAnnotations()));
                    final String path = combinePaths(firstOf(clsPaths), firstOf(mtdPaths));
                    final String path2 = combinePaths(basePath, path);
                    meta.path = normalizePath(path2);
                    if (meta.baseUrl != null && meta.path != null)
                        meta.url = concatUrl(meta.baseUrl, meta.path);
                    return Optional.of(meta);
                }
            }
        }
        return Optional.empty();
    }

    private ParsedAnnotation findAnnotation(final List<ParsedAnnotation> anns, final String simpleOrQualified) {
        if (anns == null)
            return null;
        for (final ParsedAnnotation a : anns) {
            if (a == null)
                continue;
            final String n = a.getName();
            final String q = a.getQualifiedName();
            if (simpleOrQualified.equals(n) || simpleOrQualified.equals(q)
                    || (q != null && q.endsWith("." + simpleOrQualified)))
                return a;
        }
        return null;
    }

    private String firstAttr(final ParsedAnnotation ann, final String key) {
        if (ann == null || ann.getAttributes() == null)
            return null;
        final List<String> vs = ann.getAttributes().get(key);
        return (vs == null || vs.isEmpty()) ? null : vs.get(0);
    }

    private List<String> collectAstPaths(final List<ParsedAnnotation> anns) {
        final List<String> paths = new ArrayList<>();
        if (anns == null)
            return paths;
        for (final ParsedAnnotation a : anns) {
            final String n = a.getName();
            if (n == null)
                continue;
            if (n.equals("RequestMapping") || n.endsWith("Mapping")) {
                final Map<String, List<String>> attrs = a.getAttributes();
                if (attrs != null) {
                    final List<String> v = attrs.get("value");
                    final List<String> p = attrs.get("path");
                    if (v != null)
                        paths.addAll(v);
                    if (p != null)
                        paths.addAll(p);
                }
            }
        }
        return paths;
    }

    private List<String> collectAstHttpMethods(final List<ParsedAnnotation> anns) {
        final List<String> ms = new ArrayList<>();
        if (anns == null)
            return ms;
        for (final ParsedAnnotation a : anns) {
            final String n = a.getName();
            if (n == null)
                continue;
            if (n.equals("GetMapping"))
                ms.add("GET");
            else if (n.equals("PostMapping"))
                ms.add("POST");
            else if (n.equals("PutMapping"))
                ms.add("PUT");
            else if (n.equals("DeleteMapping"))
                ms.add("DELETE");
            else if (n.equals("PatchMapping"))
                ms.add("PATCH");
            else if (n.equals("RequestMapping")) {
                final Map<String, List<String>> attrs = a.getAttributes();
                if (attrs != null) {
                    final List<String> m = attrs.get("method");
                    if (m != null)
                        m.forEach(x -> ms.add(String.valueOf(x)));
                }
            }
        }
        return ms;
    }

    // ---- Bytecode metadata helpers ----
    private BytecodeAnnotationInfo findBytecodeAnnotation(
            final List<BytecodeAnnotationInfo> anns,
            final String qualified,
            final String simple) {
        if (anns == null)
            return null;
        for (final BytecodeAnnotationInfo a : anns) {
            final String q = a.getQualifiedName();
            final String n = a.getName();
            if (qualified.equals(q) || simple.equals(n) || (q != null && q.endsWith("." + simple)))
                return a;
        }
        return null;
    }

    // Overload: support multiple candidate annotation names (qualified and simple)
    private BytecodeAnnotationInfo findBytecodeAnnotation(
            final java.util.List<BytecodeAnnotationInfo> anns,
            final String[] qualified,
            final String[] simple) {
        if (anns == null)
            return null;
        final java.util.Set<String> qset = new java.util.HashSet<>();
        final java.util.Set<String> sset = new java.util.HashSet<>();
        if (qualified != null) {
            for (final String q : qualified) {
                if (q != null && !q.trim().isEmpty())
                    qset.add(q);
            }
        }
        if (simple != null) {
            for (final String s : simple) {
                if (s != null && !s.trim().isEmpty())
                    sset.add(s);
            }
        }
        for (final BytecodeAnnotationInfo a : anns) {
            final String q = a.getQualifiedName();
            final String n = a.getName();
            if (q != null && qset.contains(q))
                return a;
            if (n != null && sset.contains(n))
                return a;
            if (q != null && !sset.isEmpty()) {
                for (final String s : sset) {
                    if (q.endsWith("." + s))
                        return a;
                }
            }
        }
        return null;
    }

    private String firstAttr(final BytecodeAnnotationInfo ann, final String key) {
        if (ann == null || ann.getAttributes() == null)
            return null;
        final List<String> vs = ann.getAttributes().get(key);
        return (vs == null || vs.isEmpty()) ? null : vs.get(0);
    }

    private List<String> collectBcPaths(final List<BytecodeAnnotationInfo> anns) {
        final List<String> paths = new ArrayList<>();
        if (anns == null)
            return paths;
        for (final BytecodeAnnotationInfo a : anns) {
            final String n = a.getName();
            if (n == null)
                continue;
            if (n.equals("RequestMapping") || n.endsWith("Mapping")) {
                final Map<String, List<String>> attrs = a.getAttributes();
                if (attrs != null) {
                    final List<String> v = attrs.get("value");
                    final List<String> p = attrs.get("path");
                    if (v != null)
                        paths.addAll(v);
                    if (p != null)
                        paths.addAll(p);
                }
            }
        }
        return paths;
    }

    private List<String> collectBcHttpMethods(final List<BytecodeAnnotationInfo> anns) {
        final List<String> ms = new ArrayList<>();
        if (anns == null)
            return ms;
        for (final BytecodeAnnotationInfo a : anns) {
            final String n = a.getName();
            if (n == null)
                continue;
            if (n.equals("GetMapping"))
                ms.add("GET");
            else if (n.equals("PostMapping"))
                ms.add("POST");
            else if (n.equals("PutMapping"))
                ms.add("PUT");
            else if (n.equals("DeleteMapping"))
                ms.add("DELETE");
            else if (n.equals("PatchMapping"))
                ms.add("PATCH");
            else if (n.equals("RequestMapping")) {
                final Map<String, List<String>> attrs = a.getAttributes();
                if (attrs != null) {
                    final List<String> m = attrs.get("method");
                    if (m != null)
                        m.forEach(x -> ms.add(String.valueOf(x)));
                }
            }
        }
        return ms;
    }

    private String firstOf(final List<String> list) {
        return (list == null || list.isEmpty()) ? null : list.get(0);
    }

    private String combinePaths(final String a, final String b) {
        final String p1 = normalizePath(a);
        final String p2 = normalizePath(b);
        if (p1 == null)
            return p2;
        if (p2 == null)
            return p1;
        if (p1.endsWith("/") && p2.startsWith("/"))
            return p1.substring(0, p1.length() - 1) + p2;
        if (!p1.endsWith("/") && !p2.startsWith("/"))
            return p1 + "/" + p2;
        return p1 + p2;
    }

    private String normalizePath(final String p) {
        if (p == null || p.isEmpty())
            return null;
        String s = p.trim();
        if (!s.startsWith("/"))
            s = "/" + s;
        return s.replaceAll("//+", "/");
    }

    private String concatUrl(final String base, final String path) {
        if (base == null)
            return null;
        if (path == null)
            return base;
        if (base.endsWith("/") && path.startsWith("/"))
            return base.substring(0, base.length() - 1) + path;
        if (!base.endsWith("/") && !path.startsWith("/"))
            return base + "/" + path;
        return base + path;
    }

    private String beforeHash(final String methodFqn) {
        if (methodFqn == null)
            return null;
        final int idx = methodFqn.indexOf('#');
        return idx > 0 ? methodFqn.substring(0, idx) : null;
    }

    private static final class FeignMetadata {
        boolean isFeign;
        String feignInterface;
        String serviceName;
        String baseUrl;
        String path;
        String url;
        final List<String> httpMethods = new ArrayList<>();
    }

    private FeignMetadata resolveFeignMetadataFromBytecode(final ParsingSummary summary, final String methodFqn) {
        try {
            final String cls = beforeHash(methodFqn);
            if (cls == null)
                return null;
            if (BytecodeGavResolver.isJdkClassFqn(cls))
                return null;
            final String gav = BytecodeGavResolver.resolveGavForClassFqn(
                    summary.getModuleName(), cls, summary.getModuleDependencies());
            if (gav == null)
                return null;
            final java.nio.file.Path jar = BytecodeGavResolver.findJarPathForGav(
                    summary.getModuleDependencies(), gav);
            if (jar == null)
                return null;
            final BytecodeClassInfo bc = ExternalBytecodeScanner
                    .scanClass(jar, cls);
            if (bc == null)
                return null;
            final BytecodeAnnotationInfo feign = findFeignAnnotation(bc.getAnnotations());
            if (feign == null)
                return null;
            final FeignMetadata meta = new FeignMetadata();
            meta.isFeign = true;
            meta.feignInterface = cls;
            meta.serviceName = firstAttr(feign, "name");
            if (meta.serviceName == null)
                meta.serviceName = firstAttr(feign, "value");
            meta.baseUrl = firstAttr(feign, "url");
            final String basePath = firstAttr(feign, "path");
            final java.util.List<String> clsPaths = collectBcPaths(bc.getAnnotations());
            String mPath = null;
            final java.util.List<BytecodeMethodInfo> ms = bc.getMethods();
            for (final BytecodeMethodInfo mi : ms) {
                if (GraphUtil.norm(mi.getMethodFqn()).equals(GraphUtil.norm(methodFqn))) {
                    final java.util.List<String> http = collectBcHttpMethods(mi.getAnnotations());
                    meta.httpMethods.addAll(http);
                    final java.util.List<String> mp = collectBcPaths(mi.getAnnotations());
                    mPath = firstOf(mp);
                    break;
                }
            }
            final String path = combinePaths(firstOf(clsPaths), mPath);
            final String path2 = combinePaths(basePath, path);
            meta.path = normalizePath(path2);
            if (meta.baseUrl != null && meta.path != null)
                meta.url = concatUrl(meta.baseUrl, meta.path);
            return meta;
        } catch (Throwable ignore) {
            return null;
        }
    }
}
