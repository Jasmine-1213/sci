package com.example.cia.parser.graph.bytecode.sql.plugins;

import com.example.cia.parser.graph.BytecodeGavResolver;
import com.example.cia.parser.graph.bytecode.sql.BytecodeMethodContext;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlEvent;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlPlugin;
import com.example.cia.parser.graph.bytecode.sql.SqlEmitSink;
import com.example.cia.parser.graph.bytecode.sql.scanner.MyBatisPlusEntityResolver;
import com.example.cia.parser.graph.bytecode.sql.scanner.SimpleMyBatisPlusEntityResolver;
import com.example.cia.parser.model.ModuleComponentDependency;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlCrudType;

import java.nio.file.Path;
import java.util.*;

public final class MyBatisPlusBytecodeSqlPlugin implements BytecodeSqlPlugin {

    private static final Map<String, SqlCrudType> MP_METHOD_CRUD = createCrudMap();
    private static Map<String, SqlCrudType> createCrudMap() {
        final Map<String, SqlCrudType> m = new HashMap<>();
        // BaseMapper
        m.put("insert", SqlCrudType.CREATE);
        m.put("deleteById", SqlCrudType.DELETE);
        m.put("delete", SqlCrudType.DELETE);
        m.put("deleteBatchIds", SqlCrudType.DELETE);
        m.put("deleteByMap", SqlCrudType.DELETE);
        m.put("updateById", SqlCrudType.UPDATE);
        m.put("update", SqlCrudType.UPDATE);
        m.put("selectById", SqlCrudType.READ);
        m.put("selectBatchIds", SqlCrudType.READ);
        m.put("selectByMap", SqlCrudType.READ);
        m.put("selectOne", SqlCrudType.READ);
        m.put("selectCount", SqlCrudType.READ);
        m.put("selectList", SqlCrudType.READ);
        m.put("selectMaps", SqlCrudType.READ);
        m.put("selectObjs", SqlCrudType.READ);
        m.put("selectPage", SqlCrudType.READ);
        m.put("selectMapsPage", SqlCrudType.READ);
        // IService
        m.put("save", SqlCrudType.CREATE);
        m.put("saveBatch", SqlCrudType.CREATE);
        m.put("saveOrUpdate", SqlCrudType.UPDATE);
        m.put("updateBatchById", SqlCrudType.UPDATE);
        m.put("removeById", SqlCrudType.DELETE);
        m.put("remove", SqlCrudType.DELETE);
        m.put("removeByIds", SqlCrudType.DELETE);
        m.put("removeByMap", SqlCrudType.DELETE);
        m.put("getById", SqlCrudType.READ);
        m.put("getOne", SqlCrudType.READ);
        m.put("list", SqlCrudType.READ);
        m.put("listByIds", SqlCrudType.READ);
        m.put("page", SqlCrudType.READ);
        return m;
    }

    private final MyBatisPlusEntityResolver resolver = new SimpleMyBatisPlusEntityResolver();

    @Override public String name() { return "MYBATIS_PLUS_BYTECODE"; }

    @Override
    public void analyze(final BytecodeMethodContext context, final SqlEmitSink sink) {
        if (context == null || sink == null) return;
        final String caller = com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(context.getMethodInfo().getMethodFqn());
        final List<String> calls = context.getMethodInfo().getOutgoingCalls();
        final List<ModuleComponentDependency> deps = context.getSummary().getModuleDependencies();
        for (final String t : calls) {
            final String owner = beforeHash(t);
            final String name = extractMethodName(t);
            if (owner == null || name == null) continue;
            final SqlCrudType crud = MP_METHOD_CRUD.get(name);
            if (crud == null) continue;
            // resolve owner jar
            final String gav = BytecodeGavResolver.resolveGavForClassFqn(context.getSummary().getModuleName(), owner, deps);
            final Path jar = gav == null ? null : BytecodeGavResolver.findJarPathForGav(deps, gav);
                        MyBatisPlusEntityResolver.EntityMapping mapping = null;
            if (jar != null) {
                mapping = resolver.resolveForMapper(jar, owner)
                        .orElseGet(() -> resolver.resolveForService(jar, owner).orElse(null));
            }
            // Only emit when we can positively resolve a MyBatis-Plus mapper/service mapping.
            // This avoids false positives on plain MyBatis @Mapper interfaces (e.g. annotated @Insert),
            // where the owner is a project interface and not an MP BaseMapper/IService.
            if (mapping == null) {
                continue;
            }
            // Guard against unresolved generics that degrade to java.lang.Object
            if ("java.lang.Object".equals(mapping.getEntityFqn())) {
                continue;
            }
            final String tableName = mapping.getTableName();
            final ParsedSqlStatement stmt = new ParsedSqlStatement.Builder()
                    .identifier("mp:" + owner + "." + name)
                    .mapperNamespace(owner)
                    .mapperId(name)
                    .rawSql("MYBATIS_PLUS " + crud.name() + " " + tableName)
                    .crudType(crud)
                    .framework("MYBATIS_PLUS")
                    .addTable(tableName)
                    .build();
            sink.emit(new BytecodeSqlEvent(caller, null, stmt));
        }
    }

    private String extractMethodName(final String methodFqn) {
        if (methodFqn == null) return null;
        final int h = methodFqn.indexOf('#');
        if (h < 0) return null;
        final int lp = methodFqn.indexOf('(', h + 1);
        return lp > h ? methodFqn.substring(h + 1, lp) : methodFqn.substring(h + 1);
    }
    private String beforeHash(final String methodFqn) {
        if (methodFqn == null) return null;
        final int idx = methodFqn.indexOf('#');
        return idx > 0 ? methodFqn.substring(0, idx) : null;
    }

    private String simpleName(final String fqn) {
        if (fqn == null) return "";
        final int p = fqn.lastIndexOf('.');
        return p >= 0 ? fqn.substring(p + 1) : fqn;
    }
    private String camelToSnake(final String s) {
        if (s == null || s.isEmpty()) return s;
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isUpperCase(c)) { if (i > 0) sb.append('_'); sb.append(Character.toLowerCase(c)); }
            else sb.append(c);
        }
        return sb.toString();
    }
}


