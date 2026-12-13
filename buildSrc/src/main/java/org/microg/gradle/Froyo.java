/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gradle;

import com.android.build.api.instrumentation.AsmClassVisitorFactory;
import com.android.build.api.instrumentation.ClassContext;
import com.android.build.api.instrumentation.ClassData;
import com.android.build.api.instrumentation.InstrumentationParameters;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.HashMap;
import java.util.Map;

/**
 * Android 1.5 to 2.2 for classes built for newer ones (Kotlin, coroutines, Okio, ...): what they use
 * of Android 1.6 to 2.3 goes to org.microg.gms.common.Froyo, which has a method of the same name for
 * each call and field below (the instance as the first parameter). Android 1.5 refuses a whole class
 * over one method or field it does not know, even where the code would never get there. (R8 puts
 * calls of still newer methods into classes of their own.)
 */
public abstract class Froyo implements AsmClassVisitorFactory<InstrumentationParameters.None> {
    private static final String TARGET = "org/microg/gms/common/Froyo";
    private static final String CHARSET = "Ljava/nio/charset/Charset;)V";
    /** "owner.name+descriptor" to the replacement's descriptor. */
    private static final Map<String, String> CALLS = new HashMap<>();
    /** "owner.name" of a field that is read to the replacement's descriptor. */
    private static final Map<String, String> FIELDS = new HashMap<>();

    static {
        call("java/util/Arrays", "copyOf", "([BI)[B", true);
        call("java/util/Arrays", "copyOf", "([Ljava/lang/Object;I)[Ljava/lang/Object;", true);
        call("java/util/Arrays", "copyOf", "([Ljava/lang/Object;ILjava/lang/Class;)[Ljava/lang/Object;", true);
        call("java/util/Arrays", "copyOf", "([CI)[C", true);
        call("java/util/Arrays", "copyOf", "([II)[I", true);
        call("java/util/Arrays", "copyOf", "([JI)[J", true);
        call("java/util/Arrays", "copyOfRange", "([BII)[B", true);
        call("java/util/Arrays", "copyOfRange", "([Ljava/lang/Object;II)[Ljava/lang/Object;", true);
        call("java/util/Collections", "newSetFromMap", "(Ljava/util/Map;)Ljava/util/Set;", true);
        call("java/util/concurrent/locks/LockSupport", "park", "(Ljava/lang/Object;)V", true);
        call("java/util/concurrent/locks/LockSupport", "parkNanos", "(Ljava/lang/Object;J)V", true);
        call("java/util/concurrent/atomic/AtomicReferenceFieldUpdater", "lazySet", "(Ljava/lang/Object;Ljava/lang/Object;)V", false);
        call("java/util/concurrent/atomic/AtomicReferenceArray", "lazySet", "(ILjava/lang/Object;)V", false);
        call("java/lang/String", "isEmpty", "()Z", false);
        call("java/lang/String", "getBytes", "(Ljava/nio/charset/Charset;)[B", false);
        call("android/content/SharedPreferences$Editor", "apply", "()V", false);
        call("android/content/Intent", "setPackage", "(Ljava/lang/String;)Landroid/content/Intent;", false);
        call("android/database/sqlite/SQLiteDatabase", "insertWithOnConflict",
                "(Ljava/lang/String;Ljava/lang/String;Landroid/content/ContentValues;I)J", false);
        call("android/opengl/GLES10", "glGetString", "(I)Ljava/lang/String;", true);
        call("android/util/Base64", "decode", "(Ljava/lang/String;I)[B", true);
        call("android/util/Base64", "encodeToString", "([BI)Ljava/lang/String;", true);

        field("java/util/Locale", "ROOT", "Ljava/util/Locale;", true);
        field("android/os/Build$VERSION", "SDK_INT", "I", true);
        field("android/os/Build$VERSION", "CODENAME", "Ljava/lang/String;", true);
        for (String name : new String[]{"CPU_ABI", "CPU_ABI2", "MANUFACTURER", "BOOTLOADER", "HARDWARE", "RADIO", "SERIAL"}) {
            field("android/os/Build", name, "Ljava/lang/String;", true);
        }
        // (Kotlin finds no version before 1.6, and takes that for the newest one.)
        for (String jdk : new String[]{"jdk7/JDK7", "jdk8/JDK8"}) {
            field("kotlin/internal/" + jdk + "PlatformImplementations$ReflectSdkVersion", "sdkVersion", "Ljava/lang/Integer;", true);
        }
        field("android/content/pm/ApplicationInfo", "targetSdkVersion", "I", false);
        field("android/content/pm/ConfigurationInfo", "reqGlEsVersion", "I", false);
        field("android/content/res/Configuration", "screenLayout", "I", false);
        field("android/util/DisplayMetrics", "densityDpi", "I", false);
    }

    private static void call(String owner, String name, String descriptor, boolean isStatic) {
        CALLS.put(owner + "." + name + descriptor, isStatic ? descriptor : "(L" + owner + ";" + descriptor.substring(1));
    }

    private static void field(String owner, String name, String type, boolean isStatic) {
        FIELDS.put(owner + "." + name, (isStatic ? "()" : "(L" + owner + ";)") + type);
    }

    // For Cupcake's check: what does not stay as it is.
    static boolean replacesCall(String owner, String name, String descriptor) {
        return CALLS.containsKey(owner + "." + name + descriptor) || owner.equals("java/util/ServiceLoader");
    }

    static boolean replacesConstructor(String owner, String name, String descriptor) {
        return owner.equals("java/lang/String") && name.equals("<init>") && descriptor.endsWith(CHARSET);
    }

    static boolean replacesField(String owner, String name) {
        return FIELDS.containsKey(owner + "." + name);
    }

    @Override
    public boolean isInstrumentable(ClassData data) {
        return !data.getClassName().startsWith(TARGET.replace('/', '.'));
    }

    @Override
    public ClassVisitor createClassVisitor(ClassContext context, ClassVisitor next) {
        return new ClassVisitor(Opcodes.ASM9, next) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new Calls(super.visitMethod(access, name, descriptor, signature, exceptions));
            }
        };
    }

    private static final class Calls extends MethodVisitor {
        Calls(MethodVisitor next) {
            super(Opcodes.ASM9, next);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
            String replacement = opcode == Opcodes.INVOKESPECIAL ? null : CALLS.get(owner + "." + name + descriptor);
            if (replacement != null) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, TARGET, name, replacement, false);
            } else if (owner.equals("java/lang/String") && name.equals("<init>") && descriptor.endsWith(CHARSET)) {
                // The same constructor with the charset's name.
                super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/nio/charset/Charset", "name", "()Ljava/lang/String;", false);
                super.visitMethodInsn(opcode, owner, name, descriptor.replace(CHARSET, "Ljava/lang/String;)V"), false);
            } else if (owner.equals("java/util/ServiceLoader")) {
                super.visitMethodInsn(opcode, TARGET + "$Services", name, descriptor.replace(owner, TARGET + "$Services"), false);
            } else {
                super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
            }
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
            boolean reads = opcode == Opcodes.GETSTATIC || opcode == Opcodes.GETFIELD;
            String replacement = reads ? FIELDS.get(owner + "." + name) : null;
            if (replacement != null) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, TARGET, name, replacement, false);
            } else {
                super.visitFieldInsn(opcode, owner, name, descriptor);
            }
        }
    }
}
