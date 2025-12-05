package com.example.cia.parser.graph.bytecode.sql.scanner;

import com.example.cia.parser.bytecode.BytecodeClassInfo;
import com.example.cia.parser.bytecode.BytecodeMethodInfo;
import com.example.cia.parser.model.SqlCrudType;
import org.objectweb.asm.*;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.jar.JarFile;

/**
 * Naive JDBC SQL sniffer: looks for LDC string used as first argument of
 * JdbcTemplate/NamedParameterJdbcTemplate/Connection.prepareStatement.
 */
public final class SimpleJdbcBytecodeSqlSniffer implements JdbcBytecodeSqlSniffer {

    private static final Set<String> JT_OWNERS = new HashSet<String>() {{
        add("org/springframework/jdbc/core/JdbcTemplate");
        add("org/springframework/jdbc/core/namedparam/NamedParameterJdbcTemplate");
    }};
    private static final Set<String> JT_METHODS = new HashSet<String>() {{
        add("query"); add("queryForObject"); add("queryForList"); add("queryForMap");
        add("update"); add("batchUpdate"); add("execute");
    }};

    @Override
    public List<SqlSnippet> sniff(final Path jarPath, final BytecodeClassInfo classInfo, final BytecodeMethodInfo methodInfo) {
        final List<SqlSnippet> out = new ArrayList<>();
        if (jarPath == null || classInfo == null || methodInfo == null) return out;
        final String entryName = classInfo.getClassFqn() == null ? null : classInfo.getClassFqn().replace('.', '/') + ".class";
        if (entryName == null) return out;
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            final ZipEntry e = jar.getEntry(entryName);
            if (e == null) return out;
            try (InputStream is = jar.getInputStream(e)) {
                final ClassReader cr = new ClassReader(is);
                final String targetName = extractName(methodInfo.getMethodFqn());
                final int targetParamCount = methodInfo.getParameterTypes() == null ? -1 : methodInfo.getParameterTypes().size();
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(final int access, final String name, final String descriptor, final String signature, final String[] exceptions) {
                        if (!name.equals(targetName)) return null;
                        if (targetParamCount >= 0) {
                            final int argNum = Type.getArgumentTypes(descriptor).length;
                            if (argNum != targetParamCount) return null;
                        }
                        return new SniffVisitor(out);
                    }
                }, 0);
            }
        } catch (Exception ignore) { }
        return out;
    }

    private static final class SniffVisitor extends MethodVisitor {
        private final List<SqlSnippet> out;
        private String lastString;
        private Integer currentLine;
        SniffVisitor(final List<SqlSnippet> out) {
            super(Opcodes.ASM9); this.out = out;
        }
        @Override public void visitLdcInsn(final Object value) {
            if (value instanceof String) {
                lastString = (String) value;
            }
        }
        @Override public void visitLineNumber(final int line, final Label start) {
            currentLine = line;
        }
        @Override public void visitMethodInsn(final int opcode, final String owner, final String name, final String descriptor, final boolean isInterface) {
            if (lastString == null) return;
            if (isJdbcTarget(owner, name, descriptor)) {
                final String sql = lastString;
                final SqlCrudType crud = crudFromSql(sql);
                out.add(new SqlSnippet(sql, crud, currentLine));
                lastString = null; // consume
            }
        }
        private boolean isJdbcTarget(final String owner, final String name, final String desc) {
            if (owner == null) return false;
            if ("java/sql/Connection".equals(owner) && "prepareStatement".equals(name)) {
                final Type[] args = Type.getArgumentTypes(desc);
                return args.length >= 1 && Type.getType(String.class).equals(args[0]);
            }
            if (JT_OWNERS.contains(owner) && JT_METHODS.contains(name)) {
                final Type[] args = Type.getArgumentTypes(desc);
                return args.length >= 1 && Type.getType(String.class).equals(args[0]);
            }
            return false;
        }
        private SqlCrudType crudFromSql(final String sql) {
            if (sql == null) return SqlCrudType.UNKNOWN;
            final String s = sql.trim().toLowerCase(java.util.Locale.ENGLISH);
            if (s.startsWith("select")) return SqlCrudType.READ;
            if (s.startsWith("insert")) return SqlCrudType.CREATE;
            if (s.startsWith("update")) return SqlCrudType.UPDATE;
            if (s.startsWith("delete")) return SqlCrudType.DELETE;
            return SqlCrudType.UNKNOWN;
        }
    }

    private String extractName(final String methodFqn) {
        if (methodFqn == null) return null;
        final int h = methodFqn.indexOf('#');
        if (h < 0) return null;
        final int lp = methodFqn.indexOf('(', h + 1);
        return lp > h ? methodFqn.substring(h + 1, lp) : methodFqn.substring(h + 1);
    }
}




