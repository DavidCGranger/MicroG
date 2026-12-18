/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gradle;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Finds what classes use of newer Androids than the one they run on (by the SDK's api-versions.xml) and
 * Froyo does not replace: there it ends the app, or (before Android 2) fails the whole class.
 */
public final class OldApi {
    private final int api;
    private final Map<String, Type> android = new HashMap<>();
    private final Map<String, List<String>> own = new HashMap<>();
    private final TreeSet<String> problems = new TreeSet<>();

    private OldApi(int api) {
        this.api = api;
    }

    private static final class Type {
        int since = 1;
        final Map<String, Integer> members = new HashMap<>();
        final Map<String, Integer> parents = new HashMap<>();
    }

    /**
     * Fails if a class of the folders whose name starts with one of the prefixes (and is not left out) uses
     * something newer than that API level. What the app itself brings under Android's own names, for
     * Androids without it, is in bundled (or null).
     */
    public static void check(int api, File levels, File bundled, List<File> classes, List<String> leftOut,
                             List<String> prefixes) throws Exception {
        OldApi check = new OldApi(api);
        check.read(levels);
        if (bundled != null) for (Path file : classes(bundled)) check.bundle(new ClassReader(Files.readAllBytes(file)));
        List<Path> files = new ArrayList<>();
        for (File folder : classes) files.addAll(classes(folder));
        List<ClassReader> wanted = new ArrayList<>();
        for (Path file : files) {
            ClassReader reader = new ClassReader(Files.readAllBytes(file));
            List<String> parents = new ArrayList<>(List.of(reader.getInterfaces()));
            parents.add(reader.getSuperName());
            check.own.put(reader.getClassName(), parents);
            if (!leftOut.contains(reader.getClassName()) && prefixes.stream().anyMatch(reader.getClassName()::startsWith)) wanted.add(reader);
        }
        for (String prefix : prefixes) {
            if (wanted.stream().noneMatch(reader -> reader.getClassName().startsWith(prefix))) throw new IOException("No class " + prefix);
        }
        for (ClassReader reader : wanted) check.look(reader);
        if (!check.problems.isEmpty()) throw new IOException("Newer than API " + api + ":\n  " + String.join("\n  ", check.problems));
    }

    /**
     * Fails if a class of those libraries has one of Java's own above it that is newer than that API level and not in the
     * libraries: it does not load there. (Left out: classes whose name starts with one of those.)
     */
    public static void checkParents(int api, File levels, Iterable<File> jars, List<String> leftOut) throws Exception {
        OldApi check = new OldApi(api);
        check.read(levels);
        List<ClassReader> all = new ArrayList<>();
        for (File jar : jars) {
            if (!jar.getName().endsWith(".jar") || !jar.exists()) continue;
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar)) {
                for (java.util.zip.ZipEntry entry : java.util.Collections.list(zip.entries())) {
                    if (entry.getName().endsWith(".class") && !entry.getName().startsWith("META-INF/")) all.add(new ClassReader(zip.getInputStream(entry).readAllBytes()));
                }
            }
        }
        for (ClassReader reader : all) check.own.put(reader.getClassName(), List.of());
        for (ClassReader reader : all) {
            if (leftOut.stream().anyMatch(reader.getClassName()::startsWith)) continue;
            List<String> parents = new ArrayList<>(List.of(reader.getInterfaces()));
            if (reader.getSuperName() != null) parents.add(reader.getSuperName());
            for (String parent : parents) {
                if (parent.startsWith("java") && !check.own.containsKey(parent)) check.type(parent, reader.getClassName());
            }
        }
        if (!check.problems.isEmpty()) throw new IOException("Newer than API " + api + ":\n  " + String.join("\n  ", check.problems));
    }

    private static List<Path> classes(File folder) throws IOException {
        try (Stream<Path> all = Files.walk(folder.toPath())) {
            return all.filter(file -> file.toString().endsWith(".class")).collect(Collectors.toList());
        }
    }

    /** Only what our version of the class has is there. */
    private void bundle(ClassReader reader) {
        Type type = android.computeIfAbsent(reader.getClassName(), name -> new Type());
        type.since = 1;
        type.parents.replaceAll((name, since) -> 1);
        Map<String, Integer> here = new HashMap<>();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                here.put(name + descriptor, 1);
                return null;
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                here.put(name, 1);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        type.members.replaceAll((name, since) -> Math.max(since, api + 1));
        type.members.putAll(here);
    }

    private void read(File levels) throws Exception {
        Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(levels).getDocumentElement();
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element)) continue;
            Type type = new Type();
            type.since = since((Element) node, 1);
            android.put(((Element) node).getAttribute("name"), type);
            for (Node part = node.getFirstChild(); part != null; part = part.getNextSibling()) {
                if (!(part instanceof Element)) continue;
                boolean isParent = part.getNodeName().equals("extends") || part.getNodeName().equals("implements");
                (isParent ? type.parents : type.members).put(((Element) part).getAttribute("name"), since((Element) part, type.since));
            }
        }
    }

    private static int since(Element element, int otherwise) {
        String since = element.getAttribute("since");
        return since.isEmpty() ? otherwise : Integer.parseInt(since.split("\\.")[0]);
    }

    private void look(ClassReader reader) {
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String descriptor, String signature, String[] exceptions) {
                String at = reader.getClassName() + "." + method;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                        boolean replaced = opcode != Opcodes.INVOKESPECIAL && Froyo.replacesCall(owner, name, descriptor)
                                || Froyo.replacesConstructor(owner, name, descriptor)
                                // D8 has its own for these static ones.
                                || opcode == Opcodes.INVOKESTATIC && owner.startsWith("java/lang/") && name.equals("hashCode");
                        if (!replaced) member(owner, name + descriptor, at);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                        if (!Froyo.replacesField(owner, name)) member(owner, name, at);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap, Object... arguments) {
                        for (Object argument : arguments) {
                            if (!(argument instanceof Handle)) continue;
                            Handle handle = (Handle) argument;
                            if (!Froyo.replacesCall(handle.getOwner(), handle.getName(), handle.getDesc())) {
                                member(handle.getOwner(), handle.getName() + handle.getDesc(), at);
                            }
                        }
                    }

                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        type(type, at);
                    }

                    @Override
                    public void visitTryCatchBlock(org.objectweb.asm.Label start, org.objectweb.asm.Label end,
                                                   org.objectweb.asm.Label handler, String type) {
                        if (type != null) type(type, at);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG);
    }

    private void type(String name, String at) {
        Type type = android.get(name);
        if (type != null && type.since > api) problems.add(name + " (API " + type.since + "): " + at);
    }

    private void member(String owner, String member, String at) {
        int since = since(owner, member);
        if (since > api && since != Integer.MAX_VALUE) problems.add(owner + "." + member + " (API " + since + "): " + at);
    }

    /** The first version the member can be called on that class in; MAX_VALUE if it is none of Android's. */
    private int since(String owner, String member) {
        Type type = android.get(owner);
        int since = Integer.MAX_VALUE;
        if (type != null) {
            Integer here = type.members.get(member);
            if (here != null) since = Math.max(here, type.since);
            for (Map.Entry<String, Integer> parent : type.parents.entrySet()) {
                int there = since(parent.getKey(), member);
                if (there != Integer.MAX_VALUE) since = Math.min(since, Math.max(Math.max(there, parent.getValue()), type.since));
            }
        } else if (own.containsKey(owner)) {
            for (String parent : own.get(owner)) since = Math.min(since, since(parent, member));
        }
        return since;
    }
}
