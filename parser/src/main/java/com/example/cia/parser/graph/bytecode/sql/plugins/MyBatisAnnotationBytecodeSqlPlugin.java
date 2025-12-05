package com.example.cia.parser.graph.bytecode.sql.plugins;

import com.example.cia.parser.graph.bytecode.sql.BytecodeMethodContext;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlEvent;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlPlugin;
import com.example.cia.parser.graph.bytecode.sql.SqlEmitSink;
import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlCrudType;
import com.example.cia.parser.service.SqlColumnUsageExtractor;
import org.objectweb.asm.*;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.jar.JarFile;

/**
 * Detects MyBatis annotation-based SQL on mapper methods in bytecode.
 * Supports @Select/@Insert/@Update/@Delete with String or String[] value.
 */
public final class MyBatisAnnotationBytecodeSqlPlugin implements BytecodeSqlPlugin {

    private static final String ANN_SELECT = "Lorg/apache/ibatis/annotations/Select;";
    private static final String ANN_INSERT = "Lorg/apache/ibatis/annotations/Insert;";
    private static final String ANN_UPDATE = "Lorg/apache/ibatis/annotations/Update;";
    private static final String ANN_DELETE = "Lorg/apache/ibatis/annotations/Delete;";

    private final SqlColumnUsageExtractor columnExtractor = new SqlColumnUsageExtractor();

    @Override public String name() { return "MYBATIS_ANNOTATION_BYTECODE"; }

    @Override
    public void analyze(final BytecodeMethodContext context, final SqlEmitSink sink) {
        if (context == null || sink == null) return;
        final String methodName = extractMethodName(context.getMethodInfo().getMethodFqn());
        final int paramCount = context.getMethodInfo().getParameterTypes() == null
                ? -1 : context.getMethodInfo().getParameterTypes().size();
        if (methodName == null) return;

        final Path jar = context.getJarPath();
        final String classFqn = context.getClassInfo().getClassFqn();
        final String entryName = classFqn == null ? null : classFqn.replace('.', '/') + ".class";
        if (jar == null || classFqn == null || entryName == null) return;

        try (JarFile jarFile = new JarFile(jar.toFile())) {
            final ZipEntry entry = jarFile.getEntry(entryName);
            if (entry == null) return;
            try (InputStream is = jarFile.getInputStream(entry)) {
                final ClassReader cr = new ClassReader(is);
                final Holder holder = new Holder();
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                        if (!name.equals(methodName)) return null;
                        if (paramCount >= 0) {
                            final int argNum = org.objectweb.asm.Type.getArgumentTypes(descriptor).length;
                            if (argNum != paramCount) return null;
                        }
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public AnnotationVisitor visitAnnotation(final String desc, final boolean visible) {
                                if (isMyBatisCrudAnnotation(desc)) {
                                    return new CollectSqlAnnotationVisitor(desc, s -> holder.add(desc, s));
                                }
                                return super.visitAnnotation(desc, visible);
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

                if (!holder.hasAny()) return;
                for (final CrudSql cs : holder.toCrudSqlList()) {
                    final ParsedSqlStatement stmt = buildParsed(classFqn, methodName, cs.sql, cs.crudType);
                    final String src = com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(
                            context.getMethodInfo().getMethodFqn());
                    sink.emit(new BytecodeSqlEvent(src, null, stmt));
                }
            }
        } catch (Exception ignore) {
            // ignore
        }
    }

    private boolean isMyBatisCrudAnnotation(final String desc) {
        return ANN_SELECT.equals(desc) || ANN_INSERT.equals(desc) || ANN_UPDATE.equals(desc) || ANN_DELETE.equals(desc);
    }

    private SqlCrudType crudFromDesc(final String desc) {
        if (ANN_SELECT.equals(desc)) return SqlCrudType.READ;
        if (ANN_INSERT.equals(desc)) return SqlCrudType.CREATE;
        if (ANN_UPDATE.equals(desc)) return SqlCrudType.UPDATE;
        if (ANN_DELETE.equals(desc)) return SqlCrudType.DELETE;
        return SqlCrudType.UNKNOWN;
    }

    private ParsedSqlStatement buildParsed(final String namespace, final String id, final String rawSql,
                                           final SqlCrudType crudType) {
        final String sanitized = sanitizePlaceholders(rawSql);
        final ParsedSqlStatement.Builder b = new ParsedSqlStatement.Builder()
                .identifier("mapper-ann:" + namespace + "." + id)
                .mapperNamespace(namespace)
                .mapperId(id)
                .rawSql(sanitized)
                .crudType(crudType)
                .framework("MYBATIS_ANNOTATION");
        try {
            final String sqlPlusSemi = sanitized == null ? "" : (sanitized.endsWith(";") ? sanitized : sanitized + ";");
            final net.sf.jsqlparser.statement.Statements statements = net.sf.jsqlparser.parser.CCJSqlParserUtil.parseStatements(sqlPlusSemi);
            final net.sf.jsqlparser.util.TablesNamesFinder finder = new net.sf.jsqlparser.util.TablesNamesFinder();
            for (final net.sf.jsqlparser.statement.Statement st : statements.getStatements()) {
                for (final String t : finder.getTableList(st)) b.addTable(t);
                for (final ParsedSqlColumnUse use : columnExtractor.extractFromStatement(st)) {
                    b.addColumnUse(use.getTable(), use.getColumn(), use.getRole());
                }
            }
        } catch (net.sf.jsqlparser.JSQLParserException ignore) {}
        return b.build();
    }

    private String sanitizePlaceholders(final String sql) {
        if (sql == null) return null;
        return sql.replaceAll("#\\{[^}]+}", "?").replaceAll("\\$\\{[^}]+}", "?");
    }

    private String extractMethodName(final String methodFqn) {
        if (methodFqn == null) return null;
        final int h = methodFqn.indexOf('#');
        if (h < 0) return null;
        final int lp = methodFqn.indexOf('(', h + 1);
        final String part = lp > h ? methodFqn.substring(h + 1, lp) : methodFqn.substring(h + 1);
        return part == null ? null : part.trim();
    }

    private static final class CrudSql {
        final String sql; final SqlCrudType crudType;
        CrudSql(final String sql, final SqlCrudType crudType) { this.sql = sql; this.crudType = crudType; }
    }

    private static final class Holder {
        private final List<CrudSql> list = new ArrayList<>();
        void add(final String desc, final String sql) {
            if (sql == null || sql.trim().isEmpty()) return;
            final SqlCrudType ct = ANN_SELECT.equals(desc) ? SqlCrudType.READ
                    : ANN_INSERT.equals(desc) ? SqlCrudType.CREATE
                    : ANN_UPDATE.equals(desc) ? SqlCrudType.UPDATE
                    : ANN_DELETE.equals(desc) ? SqlCrudType.DELETE
                    : SqlCrudType.UNKNOWN;
            list.add(new CrudSql(sql, ct));
        }
        boolean hasAny() { return !list.isEmpty(); }
        List<CrudSql> toCrudSqlList() { return new ArrayList<>(list); }
    }

    private static final class CollectSqlAnnotationVisitor extends AnnotationVisitor {
        private final String desc;
        private final java.util.function.Consumer<String> consumer;
        CollectSqlAnnotationVisitor(final String desc, final java.util.function.Consumer<String> consumer) {
            super(Opcodes.ASM9);
            this.desc = desc; this.consumer = consumer;
        }
        @Override public void visit(final String name, final Object value) {
            if ("value".equals(name) && value instanceof String) consumer.accept((String) value);
        }
        @Override public AnnotationVisitor visitArray(final String name) {
            if (!"value".equals(name)) return super.visitArray(name);
            return new AnnotationVisitor(Opcodes.ASM9) {
                @Override public void visit(final String name, final Object value) {
                    if (value instanceof String) consumer.accept((String) value);
                }
            };
        }
    }
}





