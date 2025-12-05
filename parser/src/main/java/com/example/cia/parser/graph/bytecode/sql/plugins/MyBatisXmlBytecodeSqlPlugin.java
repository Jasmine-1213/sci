package com.example.cia.parser.graph.bytecode.sql.plugins;

import com.example.cia.parser.graph.BytecodeGavResolver;
import com.example.cia.parser.graph.bytecode.sql.BytecodeMethodContext;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlEvent;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlPlugin;
import com.example.cia.parser.graph.bytecode.sql.SqlEmitSink;
import com.example.cia.parser.graph.bytecode.sql.scanner.MyBatisXmlJarScanner;
import com.example.cia.parser.graph.bytecode.sql.scanner.SimpleMyBatisXmlJarScanner;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.util.FqnNormalizer;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Bytecode plugin that binds MyBatis XML (namespace,id) to called mapper methods.
 *
 * Strategy:
 * - Index current method's owner JAR for mapper XMLs.
 * - Inspect this method's outgoing calls; for each call target owner class, resolve its JAR and index it too.
 * - For each target owner FQN + methodName, attempt (namespace, id) match in any indexed JAR.
 * - Emit EXECUTES_SQL from the caller method to the matched SQL.
 */
public final class MyBatisXmlBytecodeSqlPlugin implements BytecodeSqlPlugin {

    private final MyBatisXmlJarScanner scanner = new SimpleMyBatisXmlJarScanner();

    @Override public String name() { return "MYBATIS_XML_BYTECODE"; }

    @Override
    public void analyze(final BytecodeMethodContext context, final SqlEmitSink sink) {
        if (context == null || sink == null) return;
        // index current jar (may contain mapper interfaces/xml)
        scanner.indexJar(context.getJarPath());

        final String callerFqn = FqnNormalizer.normalizeMethodFqn(context.getMethodInfo().getMethodFqn());

        // Case 1: current method itself may be a mapper method
        final String selfNs = context.getClassInfo().getClassFqn();
        final String selfId = extractMethodName(context.getMethodInfo().getMethodFqn());
        if (selfNs != null && selfId != null) {
            final Optional<ParsedSqlStatement> selfStmt = scanner.find(selfNs, selfId);
            if (selfStmt.isPresent()) {
                sink.emit(new BytecodeSqlEvent(callerFqn, null, selfStmt.get()));
            }
        }

        // Case 2: scan outgoing calls for mapper interface methods
        final List<String> calls = context.getMethodInfo().getOutgoingCalls();
        final List<ModuleComponentDependency> deps = context.getSummary().getModuleDependencies();
        for (final String t : calls) {
            if (t == null || t.isEmpty()) continue;
            final String owner = beforeHash(t);
            final String id = extractMethodName(t);
            if (owner == null || id == null) continue;
            // resolve jar for owner class and index it for XML
            tryIndexOwnerJar(owner, deps, context.getSummary().getModuleName());
            final Optional<ParsedSqlStatement> hit = scanner.find(owner, id);
            if (hit.isPresent()) {
                sink.emit(new BytecodeSqlEvent(callerFqn, null, hit.get()));
            }
        }
    }

    private void tryIndexOwnerJar(final String ownerFqn, final List<ModuleComponentDependency> deps, final String moduleName) { if (ownerFqn == null || deps == null) return; final String gav = BytecodeGavResolver.resolveGavForClassFqn(moduleName, ownerFqn, deps);
        if (gav == null) return;
        final Path jar = BytecodeGavResolver.findJarPathForGav(deps, gav);
        if (jar != null) scanner.indexJar(jar);
    }

    private String extractMethodName(final String methodFqn) {
        if (methodFqn == null) return null;
        final int h = methodFqn.indexOf('#');
        if (h < 0) return null;
        final int lp = methodFqn.indexOf('(', h + 1);
        final String part = lp > h ? methodFqn.substring(h + 1, lp) : methodFqn.substring(h + 1);
        return part == null ? null : part.trim();
    }

    private String beforeHash(final String methodFqn) {
        if (methodFqn == null) return null;
        final int idx = methodFqn.indexOf('#');
        return idx > 0 ? methodFqn.substring(0, idx) : null;
    }
}




