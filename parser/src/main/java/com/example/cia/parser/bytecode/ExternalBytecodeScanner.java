package com.example.cia.parser.bytecode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.function.Consumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.signature.SignatureReader;
import org.objectweb.asm.signature.SignatureVisitor;

public final class ExternalBytecodeScanner {

    private static final Map<String, BytecodeClassInfo> CACHE = new ConcurrentHashMap<>();

    private ExternalBytecodeScanner() {}

    public static BytecodeClassInfo scanClass(final Path jarPath, final String classFqn) {
        if (jarPath == null || classFqn == null || classFqn.isEmpty() || !Files.isRegularFile(jarPath)) {
            return new BytecodeClassInfo(classFqn == null ? "" : classFqn, new ArrayList<>(),
                    java.util.Collections.emptyList(), java.util.Collections.emptyList());
        }
        final String cacheKey = jarPath.toString() + "|" + classFqn;
        final BytecodeClassInfo cached = CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        final String entryName = classFqn.replace('.', '/') + ".class";
        try (JarFile jarFile = new JarFile(jarPath.toFile())) {
            final ZipEntry entry = jarFile.getEntry(entryName);
            if (entry == null) {
                final BytecodeClassInfo r = new BytecodeClassInfo(classFqn, new ArrayList<>(), java.util.Collections.emptyList(), java.util.Collections.emptyList());
                CACHE.put(cacheKey, r);
                return r;
            }
            try (InputStream is = jarFile.getInputStream(entry)) {
                final ClassReader cr = new ClassReader(is);
                final List<BytecodeMethodInfo> methods = new ArrayList<>();
                final List<BytecodeFieldInfo> fields = new ArrayList<>();
                final List<BytecodeAnnotationInfo> classAnns = new ArrayList<>();
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    private String currentClass;
                    @Override
                    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                        this.currentClass = name == null ? null : name.replace('/', '.');
                    }
                    @Override
                    public org.objectweb.asm.AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
                        final String qn = descriptorToQualifiedName(descriptor);
                        final String simple = simpleName(qn);
                        final java.util.Map<String, java.util.List<String>> attrs = new java.util.LinkedHashMap<>();
                        return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                            @Override
                            public void visit(final String an, final Object value) {
                                if (value == null) return;
                                attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(value));
                            }
                            @Override
                            public void visitEnum(final String an, final String desc, final String val) {
                                attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(val));
                            }
                            @Override
                            public org.objectweb.asm.AnnotationVisitor visitArray(final String an) {
                                return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                                    @Override public void visit(final String name, final Object value) { if (value != null) attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(value)); }
                                    @Override public void visitEnum(final String name, final String desc, final String val) { attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(val)); }
                                };
                            }
                            @Override
                            public void visitEnd() {
                                classAnns.add(new BytecodeAnnotationInfo(simple, qn, attrs));
                            }
                        };
                    }
                    @Override
                    public MethodVisitor visitMethod(final int access, final String name, final String descriptor, final String signature, final String[] exceptions) {
                        final boolean isPublic = (access & Opcodes.ACC_PUBLIC) != 0;
                        final boolean isProtected = (access & Opcodes.ACC_PROTECTED) != 0;
                        final List<String> argTypes = new ArrayList<>();
                        if (signature != null && !signature.isEmpty()) {
                            final ParsedMethodSignature pms = parseGenericMethodSignature(signature);
                            if (!pms.paramTypes.isEmpty()) { argTypes.clear(); argTypes.addAll(pms.paramTypes); }
                        } else {
                            Arrays.stream(Type.getArgumentTypes(descriptor)).forEach(t -> argTypes.add(toJavaType(t)));
                        }
                        final String ret = (signature != null && !signature.isEmpty()) ? (parseGenericMethodSignature(signature).returnType) : toJavaType(Type.getReturnType(descriptor));
                        final String methodFqn = buildMethodFqn(currentClass, name, argTypes);
                        final List<String> mods = new ArrayList<>();
                        if (isPublic) mods.add("public");
                        if (isProtected) mods.add("protected");
                        if ((access & Opcodes.ACC_STATIC) != 0) mods.add("static");
                        if ((access & Opcodes.ACC_ABSTRACT) != 0) mods.add("abstract");
                        final List<String> outgoing = new ArrayList<>();
                        final java.util.List<BytecodeAnnotationInfo> methodAnns = new java.util.ArrayList<>();
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String desc, boolean itf) {
                                final List<String> tArgs = new ArrayList<>();
                                Arrays.stream(Type.getArgumentTypes(desc)).forEach(t -> tArgs.add(toJavaType(t)));
                                final String ownerFqn = owner == null ? null : owner.replace('/', '.');
                                final String tgt = buildMethodFqn(ownerFqn, mName, tArgs);
                                outgoing.add(tgt);
                            }
                            @Override
                            public org.objectweb.asm.AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
                                final String qn = descriptorToQualifiedName(descriptor);
                                final String simple = simpleName(qn);
                                final java.util.Map<String, java.util.List<String>> attrs = new java.util.LinkedHashMap<>();
                                return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                                    @Override public void visit(final String an, final Object value) { if (value != null) attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(value)); }
                                    @Override public void visitEnum(final String an, final String desc, final String val) { attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(val)); }
                                    @Override public org.objectweb.asm.AnnotationVisitor visitArray(final String an) {
                                        return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                                            @Override public void visit(final String name, final Object value) { if (value != null) attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(value)); }
                                            @Override public void visitEnum(final String name, final String desc, final String val) { attrs.computeIfAbsent(an, k -> new java.util.ArrayList<>()).add(String.valueOf(val)); }
                                        };
                                    }
                                    @Override public void visitEnd() { methodAnns.add(new BytecodeAnnotationInfo(simple, qn, attrs)); }
                                };
                            }
                            @Override
                            public void visitEnd() {
                                methods.add(new BytecodeMethodInfo(methodFqn, ret, argTypes, mods, outgoing, methodAnns));
                            }
                        };
                    }
                    @Override
                    public org.objectweb.asm.FieldVisitor visitField(final int access, final String name, final String descriptor, final String signature, final Object value) {
                        final boolean isPublic = (access & Opcodes.ACC_PUBLIC) != 0;
                        final boolean isProtected = (access & Opcodes.ACC_PROTECTED) != 0;
                        final java.util.List<String> mods = new java.util.ArrayList<>();
                        if (isPublic) mods.add("public");
                        if (isProtected) mods.add("protected");
                        if ((access & Opcodes.ACC_STATIC) != 0) mods.add("static");
                        if ((access & Opcodes.ACC_FINAL) != 0) mods.add("final");
                        final String type = toJavaType(Type.getType(descriptor));
                        final String[] aliasHolder = new String[1];
                        return new org.objectweb.asm.FieldVisitor(Opcodes.ASM9) {
                            @Override
                            public org.objectweb.asm.AnnotationVisitor visitAnnotation(final String desc, final boolean visible) {
                                return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                                    @Override
                                    public void visit(final String anName, final Object v) {
                                        if (v instanceof String) {
                                            final String s = (String) v;
                                            if (isAliasDescriptor(desc) && ("value".equals(anName) || "name".equals(anName))) {
                                                if (aliasHolder[0] == null || aliasHolder[0].isEmpty()) aliasHolder[0] = s;
                                            }
                                        }
                                    }
                                    @Override
                                    public org.objectweb.asm.AnnotationVisitor visitArray(final String anName) {
                                        if ("value".equals(anName) && desc != null && desc.contains("JsonAlias")) {
                                            return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                                                @Override
                                                public void visit(final String ignored, final Object val) {
                                                    if (aliasHolder[0] == null && val instanceof String) {
                                                        aliasHolder[0] = (String) val;
                                                    }
                                                }
                                            };
                                        }
                                        return super.visitArray(anName);
                                    }
                                };
                            }
                            @Override
                            public void visitEnd() {
                                fields.add(new BytecodeFieldInfo(name, currentClass, type, mods, aliasHolder[0]));
                            }
                        };
                    }
                }, ClassReader.SKIP_FRAMES);
                final BytecodeClassInfo r = new BytecodeClassInfo(classFqn, methods, fields, classAnns);
                CACHE.put(cacheKey, r);
                return r;
            }
        } catch (IOException ignored) {
            final BytecodeClassInfo r = new BytecodeClassInfo(classFqn, new ArrayList<>(), java.util.Collections.emptyList(), java.util.Collections.emptyList());
            CACHE.put(cacheKey, r);
            return r;
        }
    }

    private static String toJavaType(final Type type) {
        if (type == null) return "";
        switch (type.getSort()) {
            case Type.VOID: return "void";
            case Type.BOOLEAN: return "boolean";
            case Type.CHAR: return "char";
            case Type.BYTE: return "byte";
            case Type.SHORT: return "short";
            case Type.INT: return "int";
            case Type.FLOAT: return "float";
            case Type.LONG: return "long";
            case Type.DOUBLE: return "double";
            case Type.ARRAY: return toJavaType(type.getElementType()) + repeat("[]", type.getDimensions());
            case Type.OBJECT: return type.getClassName();
            default: return type.getDescriptor();
        }
    }

    private static String repeat(final String s, final int times) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < times; i++) sb.append(s);
        return sb.toString();
    }

    private static final class ParsedMethodSignature {
        final java.util.List<String> paramTypes = new java.util.ArrayList<>();
        String returnType;
    }

    private static final class TypeSigWriter extends SignatureVisitor {
        private final Consumer<String> onComplete;
        private final StringBuilder sb = new StringBuilder();
        private boolean hasTypeArgs = false;
        private boolean done = false;
        private int arrayDepth = 0;

        TypeSigWriter(final int api, final Consumer<String> onComplete) {
            super(api);
            this.onComplete = onComplete;
        }
        private void completeIfNeeded() {
            if (done) return;
            for (int i = 0; i < arrayDepth; i++) sb.append("[]");
            done = true;
            if (onComplete != null) onComplete.accept(sb.toString());
        }
        @Override public void visitBaseType(char descriptor) {
            switch (descriptor) {
                case 'V': sb.append("void"); break;
                case 'Z': sb.append("boolean"); break;
                case 'C': sb.append("char"); break;
                case 'B': sb.append("byte"); break;
                case 'S': sb.append("short"); break;
                case 'I': sb.append("int"); break;
                case 'F': sb.append("float"); break;
                case 'J': sb.append("long"); break;
                case 'D': sb.append("double"); break;
                default: sb.append(descriptor);
            }
            completeIfNeeded();
        }
        @Override public void visitTypeVariable(String name) { sb.append(name); completeIfNeeded(); }
        @Override public SignatureVisitor visitArrayType() { arrayDepth++; return this; }
        @Override public void visitClassType(String name) { sb.append(name.replace('/', '.')); }
        @Override public void visitInnerClassType(String name) { sb.append('.').append(name); }
        @Override public SignatureVisitor visitTypeArgument(char wildcard) {
            if (!hasTypeArgs) { sb.append('<'); hasTypeArgs = true; }
            final String prefix = (wildcard == '+') ? "? extends " : (wildcard == '-') ? "? super " : "";
            return new TypeSigWriter(api, s -> { sb.append(prefix).append(s).append(','); });
        }
        @Override public void visitEnd() {
            if (hasTypeArgs) {
                if (sb.charAt(sb.length()-1) == ',') sb.setLength(sb.length()-1);
                sb.append('>');
            }
            completeIfNeeded();
        }
    }

    private static ParsedMethodSignature parseGenericMethodSignature(final String signature) {
        final ParsedMethodSignature parsed = new ParsedMethodSignature();
        if (signature == null || signature.isEmpty()) return parsed;
        final SignatureReader sr = new SignatureReader(signature);
        sr.accept(new SignatureVisitor(Opcodes.ASM9) {
            @Override public SignatureVisitor visitParameterType() {
                return new TypeSigWriter(Opcodes.ASM9, s -> parsed.paramTypes.add(s));
            }
            @Override public SignatureVisitor visitReturnType() {
                return new TypeSigWriter(Opcodes.ASM9, s -> parsed.returnType = s);
            }
        });
        return parsed;
    }

    private static String buildMethodFqn(final String ownerFqn, final String name, final List<String> argTypes) {
        final String args = argTypes.isEmpty() ? "()" : "(" + String.join(",", argTypes) + ")";
        return (ownerFqn == null ? "" : ownerFqn) + "#" + name + args;
    }

    private static boolean isAliasDescriptor(final String desc) {
        if (desc == null) return false;
        return desc.contains("com/fasterxml/jackson/annotation/JsonProperty")
            || desc.contains("com/fasterxml/jackson/annotation/JsonAlias")
            || desc.contains("com/alibaba/fastjson/annotation/JSONField")
            || desc.contains("com/google/gson/annotations/SerializedName")
            || desc.contains("javax/persistence/Column")
            || desc.contains("org/springframework/data/mongodb/core/mapping/Field");
    }

    private static String descriptorToQualifiedName(final String descriptor) {
        if (descriptor == null) return null;
        String d = descriptor.trim();
        if (d.startsWith("L") && d.endsWith(";")) {
            d = d.substring(1, d.length() - 1);
        }
        return d.replace('/', '.');
    }

    private static String simpleName(final String qn) {
        if (qn == null) return null;
        final int last = qn.lastIndexOf('.');
        return last < 0 ? qn : qn.substring(last + 1);
    }
}