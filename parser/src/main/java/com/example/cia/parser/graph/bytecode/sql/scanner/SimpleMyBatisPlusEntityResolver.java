package com.example.cia.parser.graph.bytecode.sql.scanner;

import org.objectweb.asm.*;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SimpleMyBatisPlusEntityResolver implements MyBatisPlusEntityResolver {

    private static final String BASE_MAPPER = "com/baomidou/mybatisplus/core/mapper/BaseMapper";
    private static final String I_SERVICE = "com/baomidou/mybatisplus/extension/service/IService";
    private static final String ANN_TABLE_NAME = "Lcom/baomidou/mybatisplus/annotation/TableName;";

    @Override
    public Optional<EntityMapping> resolveForMapper(final Path jarPath, final String mapperClassFqn) {
        final String entity = findGenericEntity(jarPath, mapperClassFqn, BASE_MAPPER);
        if (entity == null) return Optional.empty();
        return resolveForEntity(jarPath, toDot(entity));
    }

    @Override
    public Optional<EntityMapping> resolveForService(final Path jarPath, final String serviceClassFqn) {
        final String entity = findGenericEntity(jarPath, serviceClassFqn, I_SERVICE);
        if (entity == null) return Optional.empty();
        return resolveForEntity(jarPath, toDot(entity));
    }

    @Override
    public Optional<EntityMapping> resolveForEntity(final Path jarPath, final String entityClassFqn) {
        String table = null;
        if (jarPath != null && entityClassFqn != null) {
            final String entryName = entityClassFqn.replace('.', '/') + ".class";
            try (JarFile jar = new JarFile(jarPath.toFile())) {
                final java.util.zip.ZipEntry e = jar.getEntry(entryName);
                if (e != null) try (InputStream is = jar.getInputStream(e)) {
                    final ClassReader cr = new ClassReader(is);
                    final String[] holder = new String[1];
                    cr.accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override public AnnotationVisitor visitAnnotation(final String desc, final boolean visible) {
                            if (ANN_TABLE_NAME.equals(desc)) {
                                return new AnnotationVisitor(Opcodes.ASM9) {
                                    @Override public void visit(final String name, final Object value) {
                                        if ("value".equals(name) && value instanceof String) holder[0] = (String) value;
                                    }
                                };
                            }
                            return super.visitAnnotation(desc, visible);
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    table = holder[0];
                }
            } catch (Exception ignore) { }
        }
        if (table == null || table.trim().isEmpty()) {
            table = camelToSnake(simpleName(entityClassFqn));
        }
        return Optional.of(new EntityMapping(entityClassFqn, table, java.util.Collections.emptyMap(), java.util.Collections.emptySet()));
    }

    private String findGenericEntity(final Path jarPath, final String classFqn, final String targetInterfaceInternal) {
        if (jarPath == null || classFqn == null) return null;
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            final java.util.zip.ZipEntry e = jar.getEntry(classFqn.replace('.', '/') + ".class");
            if (e == null) return null;
            try (InputStream is = jar.getInputStream(e)) {
                final ClassReader cr = new ClassReader(is);
                final String[] sigHolder = new String[1];
                final String[][] interfacesHolder = new String[1][];
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                        sigHolder[0] = signature; interfacesHolder[0] = interfaces;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                final String sig = sigHolder[0];
                if (sig != null) {
                    final String ent = parseGenericEntityFromSignature(sig, targetInterfaceInternal);
                    if (ent != null) return ent;
                }
                // fallback: non-generic signature not available, try interface names
                final String[] interfaces = interfacesHolder[0];
                if (interfaces != null) {
                    for (final String itf : interfaces) {
                        if (targetInterfaceInternal.equals(itf)) return "java/lang/Object"; // unknown
                    }
                }
            }
        } catch (Exception ignore) {}
        return null;
    }

    private String parseGenericEntityFromSignature(final String signature, final String targetInterfaceInternal) {
        if (signature == null) return null;
        // naive parse: look for L<target><Entity;>
        final String pattern = "L" + Pattern.quote(targetInterfaceInternal) + "<([^>]+)>";
        final java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(signature);
        if (m.find()) {
            final String g = m.group(1);
            // expected like Lcom/example/Entity;
            if (g != null && g.startsWith("L") && g.endsWith(";")) {
                return g.substring(1, g.length() - 1);
            }
        }
        return null;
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

    private String toDot(final String internal) { return internal == null ? null : internal.replace('/', '.'); }
}



