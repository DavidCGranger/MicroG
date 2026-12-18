// SPDX-License-Identifier: Apache-2.0
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Collections;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/** MicroG's Play-provider package also contains the pre-KitKat socket wrapper.
 * Only run on the temporary bundle if the API 10 probe found the Harmony lookup. */
final class FixPlayAlpn implements Opcodes {
    private static final String ADAPTER = "okhttp3/internal/platform/android/AndroidSocketAdapter";
    private static final String OWNER = ADAPTER + "$Companion";
    private static final String WRAPPER = "com.google.android.gms.org.conscrypt.PreKitKatPlatformOpenSSLSocketImplAdapter";
    private static final String DESC = "(Ljava/lang/Class;)L" + ADAPTER + ";";

    public static void main(String[] args) throws Exception {
        URI archive = URI.create("jar:" + Path.of(args[0]).toUri());
        try (FileSystem zip = FileSystems.newFileSystem(archive, Collections.emptyMap())) {
            Path entry = zip.getPath("/" + OWNER + ".class");
            FileTime time = Files.getLastModifiedTime(entry);
            ClassReader reader = new ClassReader(Files.readAllBytes(entry));
            ClassNode type = new ClassNode();
            reader.accept(type, 0);
            if (!OWNER.equals(type.name)) throw new IllegalStateException("Unexpected OkHttp class");
            MethodNode build = type.methods.stream()
                    .filter(m -> m.name.equals("build") && m.desc.equals(DESC) && (m.access & ACC_STATIC) == 0)
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unknown OkHttp builder"));
            boolean walks = false, constructs = false;
            for (AbstractInsnNode insn : build.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    walks |= call.owner.equals("java/lang/Class") && call.name.equals("getSuperclass");
                    constructs |= call.owner.equals(ADAPTER) && call.name.equals("<init>") && call.desc.equals("(Ljava/lang/Class;)V");
                }
            }
            if (!walks || !constructs) throw new IllegalStateException("Unexpected OkHttp socket selection");

            // For this exact wrapper on API 9-18 use the methods declared on the wrapper.
            // Compare names to avoid linking the Harmony class on newer Android versions.
            InsnList guard = new InsnList();
            LabelNode original = new LabelNode();
            for (int limit : new int[]{9, 19}) {
                guard.add(new MethodInsnNode(INVOKESTATIC, "olddroid/Compat", "sdkInt", "()I", false));
                guard.add(new IntInsnNode(BIPUSH, limit));
                guard.add(new JumpInsnNode(limit == 9 ? IF_ICMPLT : IF_ICMPGE, original));
            }
            guard.add(new VarInsnNode(ALOAD, 1));
            guard.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Class", "getName", "()Ljava/lang/String;", false));
            guard.add(new LdcInsnNode(WRAPPER));
            guard.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
            guard.add(new JumpInsnNode(IFEQ, original));
            guard.add(new TypeInsnNode(NEW, ADAPTER));
            guard.add(new InsnNode(DUP));
            guard.add(new VarInsnNode(ALOAD, 1));
            guard.add(new MethodInsnNode(INVOKESPECIAL, ADAPTER, "<init>", "(Ljava/lang/Class;)V", false));
            guard.add(new InsnNode(ARETURN));
            guard.add(original);
            guard.add(new FrameNode(F_SAME, 0, null, 0, null));
            build.instructions.insert(guard);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            type.accept(writer);
            Files.write(entry, writer.toByteArray());
            Files.setLastModifiedTime(entry, time);
        }
    }
}
