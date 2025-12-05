package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.bytecode.BytecodeAnnotationInfo;
import com.example.cia.parser.bytecode.BytecodeClassInfo;
import com.example.cia.parser.bytecode.BytecodeMethodInfo;
import com.example.cia.parser.bytecode.ExternalBytecodeScanner;
import com.example.cia.parser.config.BytecodeConfig;
import com.example.cia.parser.graph.BytecodeGavResolver;
import com.example.cia.parser.graph.GraphUtil;
import com.example.cia.parser.graph.bytecode.sql.BytecodeMethodContext;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlPlugin;
import com.example.cia.parser.graph.bytecode.sql.GraphSqlEmitSink;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.CallType;
import com.example.cia.parser.model.MethodCall;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedMethod;
import com.example.cia.parser.model.ParsingSummary;

import java.nio.file.Path;
import java.util.*;

/**
 * Bytecode expansion for external calls and SQL detection, with JDK
 * namespacing.
 */
public final class BytecodeSection implements GraphSection {

    private final List<BytecodeSqlPlugin> sqlPlugins = com.example.cia.parser.graph.bytecode.sql.plugins.BytecodeSqlPlugins
            .createDefault();

    private static final class WorkItem {
        final String methodFqn; // normalized
        final String gav;
        final int depth;

        WorkItem(final String methodFqn, final String gav, final int depth) {
            this.methodFqn = methodFqn;
            this.gav = gav;
            this.depth = depth;
        }
    }

    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        if (summary == null)
            return;
        final List<ModuleComponentDependency> deps = summary.getModuleDependencies();
        if (deps == null || deps.isEmpty())
            return;

        final BytecodeConfig cfg = ctx.getBytecodeConfig() != null ? ctx.getBytecodeConfig() : new BytecodeConfig();
        final int maxDepth = Math.max(1, cfg.getAllowedMaxBytecodeDepth());
        final List<String> allow = cfg.getAllowedGroupPrefixes();
        final List<String> deny = cfg.getDeniedGroupPrefixes();

        final Set<String> internalMethods = new LinkedHashSet<>(); // TODO internalMethods unused?        
        for (final ParsedClass pc : summary.getClasses()) {
            for (final ParsedMethod pm : pc.getMethods())
                internalMethods.add(GraphUtil.norm(pm.getMethodFqn()));
        }

        final Deque<WorkItem> queue = new ArrayDeque<>();
        final Set<String> visited = new LinkedHashSet<>();

        // Seeds from AST: skip JDK seeds (avoid expanding into JDK universe)
        for (final ParsedClass pc : summary.getClasses()) {
            for (final ParsedMethod pm : pc.getMethods()) {
                for (final MethodCall call : pm.getOutgoingCalls()) {
                    final String tgt = GraphUtil.norm(call.getTargetMethod());
                    if (tgt == null || tgt.isEmpty())
                        continue;
                    final String tgtClass = beforeHash(tgt);
                    if (tgtClass == null || BytecodeGavResolver.isJdkClassFqn(tgtClass))
                        continue;
                    final String gav = BytecodeGavResolver.resolveGavForClassFqn(
                            summary.getModuleName(), tgtClass, deps);
                    if (gav == null || !BytecodeGavResolver.isGavAllowed(gav, allow, deny))
                        continue;
                    queue.addLast(new WorkItem(tgt, gav, 1));
                }
            }
        }

        while (!queue.isEmpty()) {
            final WorkItem wi = queue.removeFirst();
            final String visitKey = wi.gav + "|" + wi.methodFqn;
            if (!visited.add(visitKey)) 
                continue;

            final GraphNodeReference srcRef = new GraphNodeReference("Method", "uid",
                    GraphUtil.methodUid(wi.gav, wi.methodFqn));
            final Map<String, Object> srcProps = new HashMap<>();
            srcProps.put("fqn", wi.methodFqn);
            srcProps.put("ownerId", wi.gav);
            ctx.getAccumulator().mergeNode(srcRef, srcProps);
            // Link external bytecode method to its component version
            ctx.getAccumulator().mergeRelationship(
                    "BELONGS_TO",
                    srcRef,
                    new GraphNodeReference("ComponentVersion", "gav", wi.gav),
                    Collections.emptyMap(),
                    null);

            final String classFqn = beforeHash(wi.methodFqn);
            if (classFqn == null)
                continue;
            final Path jar = BytecodeGavResolver.findJarPathForGav(deps, wi.gav);
            if (jar == null)
                continue;
            final BytecodeClassInfo bc = ExternalBytecodeScanner.scanClass(jar, classFqn);
            if (bc == null)
                continue;

            BytecodeMethodInfo match = null;
            for (final BytecodeMethodInfo mi : bc.getMethods()) {
                if (GraphUtil.norm(mi.getMethodFqn()).equals(wi.methodFqn)) {
                    match = mi;
                    break;
                }
            }
            if (match == null)
                continue;

            // SQL bytecode plugins
            final BytecodeMethodContext mctx = new BytecodeMethodContext(jar, wi.gav, summary, bc, match);
            final GraphSqlEmitSink sink = new GraphSqlEmitSink(ctx, wi.gav);
            for (final BytecodeSqlPlugin p : sqlPlugins) {
                try {
                    p.analyze(mctx, sink);
                } catch (Throwable ignore) {
                }
            }

            // Outgoing calls from bytecode
            int seq = 0;
            for (final String tRaw : match.getOutgoingCalls()) {
                seq++;
                final String t = GraphUtil.norm(tRaw);
                final String tClass = beforeHash(t);
                String ownerForT = wi.gav;
                String tGavResolved = null;
                if (tClass != null && !BytecodeGavResolver.isJdkClassFqn(tClass)) {
                    final String g = BytecodeGavResolver.resolveGavForClassFqn(summary.getModuleName(), tClass, deps);
                    if (g != null && BytecodeGavResolver.isGavAllowed(g, allow, deny)) {
                        ownerForT = g;
                        tGavResolved = g;
                    }
                } else if (tClass != null && BytecodeGavResolver.isJdkClassFqn(tClass)) {
                    ownerForT = wi.gav + "::JDK"; // namespaced ownerId for JDK under component domain
                }
                final GraphNodeReference tgtRef = new GraphNodeReference("Method", "uid",
                        GraphUtil.methodUid(ownerForT, t));
                final Map<String, Object> tgtProps = new HashMap<>();
                tgtProps.put("fqn", t);
                tgtProps.put("ownerId", ownerForT);
                ctx.getAccumulator().mergeNode(tgtRef, tgtProps);
                final Map<String, Object> relProps = new HashMap<>();
                relProps.put("source", CallType.BYTECODE.name());
                ctx.getAccumulator().mergeRelationship("RESOLVED_CALLS", srcRef, tgtRef, relProps,
                        Integer.valueOf(seq));

                // Enrich Feign RPC (bytecode)
                try {
                    maybeEmitFeignRpcForBytecode(summary, ctx, srcRef, tgtRef, t, seq, wi.gav);
                } catch (Throwable ignore) {
                }

                if (ownerForT != null && ownerForT.indexOf("::") < 0) {
                    // Link external target method to its component version only when owner is pure
                    // GAV
                    ctx.getAccumulator().mergeRelationship(
                            "BELONGS_TO",
                            tgtRef,
                            new GraphNodeReference("ComponentVersion", "gav", ownerForT),
                            Collections.emptyMap(),
                            null);
                }
                if (tGavResolved != null && wi.depth < maxDepth)
                    queue.addLast(new WorkItem(t, tGavResolved, wi.depth + 1));
            }
        }
    }

    private static String beforeHash(final String methodFqn) {
        if (methodFqn == null)
            return null;
        final int idx = methodFqn.indexOf('#');
        return idx > 0 ? methodFqn.substring(0, idx) : null;
    }

    private void maybeEmitFeignRpcForBytecode(final ParsingSummary summary,
            final GraphBuildContext ctx,
            final GraphNodeReference srcRef,
            final GraphNodeReference tgtRef,
            final String tgtMethodFqn,
            final int lineSeq,
            final String ownerGav) {
        try {
            final String cls = beforeHash(tgtMethodFqn);
            if (cls == null)
                return;
            if (BytecodeGavResolver.isJdkClassFqn(cls))
                return;
            final String tGav = BytecodeGavResolver.resolveGavForClassFqn(
                    summary.getModuleName(), cls, summary.getModuleDependencies());
            if (tGav == null)
                return;
            final Path jar = BytecodeGavResolver.findJarPathForGav(summary.getModuleDependencies(), tGav);
            if (jar == null)
                return;
            final BytecodeClassInfo bc = ExternalBytecodeScanner.scanClass(jar, cls);
            if (bc == null)
                return;
            final BytecodeAnnotationInfo feign = findFeignAnnotation(bc.getAnnotations());
            if (feign == null)
                return;
            final String serviceName = firstAttr(feign, "name") != null ? firstAttr(feign, "name")
                    : firstAttr(feign, "value");
            final String baseUrl = firstAttr(feign, "url");
            final String basePath = firstAttr(feign, "path");
            final List<String> clsPaths = collectPaths(bc.getAnnotations());
            String mPath = null;
            final List<String> methods = new ArrayList<>();
            for (final BytecodeMethodInfo mi : bc.getMethods()) {
                if (GraphUtil.norm(mi.getMethodFqn()).equals(GraphUtil.norm(tgtMethodFqn))) {
                    methods.addAll(collectHttpMethods(mi.getAnnotations()));
                    final List<String> mp = collectPaths(mi.getAnnotations());
                    mPath = firstOf(mp);
                    break;
                }
            }
            final String path = combinePaths(firstOf(clsPaths), mPath);
            final String path2 = combinePaths(basePath, path);
            final String normPath = normalizePath(path2);
            final String url = (baseUrl != null && normPath != null) ? concatUrl(baseUrl, normPath) : null;

            final String rpcUid = ownerGav + "::rpc::" + GraphUtil.norm(tgtMethodFqn);
            final GraphNodeReference rpcRef = new GraphNodeReference("RpcService", "uid", rpcUid);
            final Map<String, Object> svcProps = new LinkedHashMap<>();
            svcProps.put("uid", rpcUid);
            svcProps.put("feignInterface", cls);
            svcProps.put("feignMethodFqn", GraphUtil.norm(tgtMethodFqn));
            if (serviceName != null)
                svcProps.put("serviceName", serviceName);
            if (baseUrl != null)
                svcProps.put("baseUrl", baseUrl);
            if (normPath != null)
                svcProps.put("path", normPath);
            if (url != null)
                svcProps.put("url", url);
            if (!methods.isEmpty())
                svcProps.put("httpMethods", methods);
            svcProps.put("ownerId", ownerGav);
            ctx.getAccumulator().mergeNode(rpcRef, svcProps);
            final Map<String, Object> crProps = new LinkedHashMap<>();
            crProps.put("source", CallType.BYTECODE.name());
            ctx.getAccumulator().mergeRelationship("CALLS_RPC", srcRef, rpcRef, crProps, Integer.valueOf(lineSeq));
            ctx.getAccumulator().mergeRelationship("MAPS_TO_RPC", tgtRef, rpcRef,
                    Collections.singletonMap("source", "FEIGN"), null);
        } catch (Throwable ignore) {
        }
    }

    
    // support multiple candidate annotation names (qualified and simple)
    private BytecodeAnnotationInfo findBytecodeAnnotation(
            final List<BytecodeAnnotationInfo> anns,
            final String[] qualified,
            final String[] simple) {
        if (anns == null) return null;
        final java.util.Set<String> qset = new java.util.HashSet<>();
        final java.util.Set<String> sset = new java.util.HashSet<>();
        if (qualified != null) {
            for (final String q : qualified) {
                if (q != null && !q.trim().isEmpty()) qset.add(q);
            }
        }
        if (simple != null) {
            for (final String s : simple) {
                if (s != null && !s.trim().isEmpty()) sset.add(s);
            }
        }
        for (final com.example.cia.parser.bytecode.BytecodeAnnotationInfo a : anns) {
            final String q = a.getQualifiedName();
            final String n = a.getName();
            if (q != null && qset.contains(q)) return a;
            if (n != null && sset.contains(n)) return a;
            if (q != null && !sset.isEmpty()) {
                for (final String s : sset) {
                    if (q.endsWith("." + s)) return a;
                }
            }
        }
        return null;
    }

    // Find Feign-like annotation by known names (qualified + simple)
    private BytecodeAnnotationInfo findFeignAnnotation(final List<BytecodeAnnotationInfo> anns) {
        final String[] QUALIFIED = new String[] {
                "org.springframework.cloud.openfeign.FeignClient",
                "com.abchina.air.accm.annotation.ApiClient"
        };
        final String[] SIMPLE = new String[] { "FeignClient", "ApiClient" };
        return findBytecodeAnnotation(anns, QUALIFIED, SIMPLE);
    }

    private String firstAttr(final com.example.cia.parser.bytecode.BytecodeAnnotationInfo ann, final String key) {
        if (ann == null || ann.getAttributes() == null)
            return null;
        final List<String> vs = ann.getAttributes().get(key);
        return (vs == null || vs.isEmpty()) ? null : vs.get(0);
    }

    private List<String> collectPaths(final List<com.example.cia.parser.bytecode.BytecodeAnnotationInfo> anns) {
        final List<String> paths = new ArrayList<>();
        if (anns == null)
            return paths;
        for (final com.example.cia.parser.bytecode.BytecodeAnnotationInfo a : anns) {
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

    private List<String> collectHttpMethods(final List<com.example.cia.parser.bytecode.BytecodeAnnotationInfo> anns) {
        final List<String> ms = new ArrayList<>();
        if (anns == null)
            return ms;
        for (final com.example.cia.parser.bytecode.BytecodeAnnotationInfo a : anns) {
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
}
