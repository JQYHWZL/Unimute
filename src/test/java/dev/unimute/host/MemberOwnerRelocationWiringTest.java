package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 归位**接在整份重写之后**：这条引用的形状必须一路穿过 tiny-remapper 后仍然对得上。
 *
 * <p>钉两件事：
 *
 * <ol>
 *   <li><b>接线在</b>：{@code GameClassRemap.apply} 打出的读数里有 {@code relocate members in=…} 那一行——
 *       这道 pass 是整份重写的一部分，不是另一个入口。</li>
 *   <li><b>结局对</b>：继承来的成员引用在产出字节里必须能解析——{@code (owner, name, desc)} 落在声明链上，
 *       不许出现「owner 是子类、名字谁都不声明」那种注册期 {@code NoSuchMethodError} 的形态。</li>
 * </ol>
 *
 * <p>关于谁把名字改对的：1.20.1 这份真实 jar 上，tiny-remapper 自己就会沿继承链传播成员名（实测：
 * 整份重写前后 {@code class_2680.<clinit>} 都是 {@code invokestatic method_28494}），所以这道 pass 在
 * 真实 jar 上一处都没挪（{@code moved=0}）。这条用例钉的是**结局**，不钉是哪一步做到的——
 * 「两个入口给出同一结论」正是这一族要防的形态。
 */
class MemberOwnerRelocationWiringTest {

    private static final String ROOT = "aaa";

    private static final String MIDDLE = "aab";

    private static final String LEAF = "aac";

    private static final String ROOT_INTERMEDIARY = "net/minecraft/class_1";

    private static final String LEAF_INTERMEDIARY = "net/minecraft/class_3";

    private static final String VOID = "()V";

    @Test
    void inheritedStaticMemberReferenceStaysResolvableAfterTheWholeRewrite(@TempDir Path directory) throws IOException {
        Path jar = jar(directory.resolve("vanilla.jar"), Map.of(
                ROOT, declaring(ROOT, "java/lang/Object", "a", VOID),
                MIDDLE, emptyType(MIDDLE, ROOT),
                LEAF, caller(LEAF, MIDDLE, LEAF, "a", VOID)));
        Path mappings = table(directory.resolve("official.tiny"), """
                tiny\t2\t0\tofficial\tmojmap\tintermediary
                c\taaa\tnet/minecraft/Alpha\tnet/minecraft/class_1
                \tm\t()V\ta\tvalue\tmethod_1
                c\taab\tnet/minecraft/Beta\tnet/minecraft/class_2
                c\taac\tnet/minecraft/Gamma\tnet/minecraft/class_3
                """);

        String output = runApply(mappings, jar);
        Map<String, byte[]> remapped = GameClassRemap.apply(mappings, jar, List.of());

        assertTrue(output.contains("relocate members in="),
                "归位必须在整份重写内部跑（这一行就是接线证据）: " + output);
        MethodInsnNode call = onlyMethodCall(remapped.get(LEAF_INTERMEDIARY));
        assertEquals("method_1", call.name, "继承来的静态成员必须写成映射表里的名字: " + call.name);
        assertTrue(resolves(remapped, call.owner, call.name, call.desc),
                "产出字节里这条引用必须解析得到（owner 或它的父链声明了它），owner=" + call.owner
                        + " name=" + call.name);
        assertFalse(remapped.containsKey(ROOT), "混淆名不许留在产出里: " + remapped.keySet());
    }

    @Test
    void unrelatedMembersAreNotTouchedByThePass(@TempDir Path directory) throws IOException {
        Path jar = jar(directory.resolve("vanilla.jar"), Map.of(
                ROOT, declaring(ROOT, "java/lang/Object", "a", VOID),
                // LEAF 自己声明 a()V：判据一，谁都不许挪。
                LEAF, declaringAndCalling(LEAF, ROOT, "a", VOID, "a")));
        Path mappings = table(directory.resolve("official.tiny"), """
                tiny\t2\t0\tofficial\tmojmap\tintermediary
                c\taaa\tnet/minecraft/Alpha\tnet/minecraft/class_1
                \tm\t()V\ta\tvalue\tmethod_1
                c\taac\tnet/minecraft/Gamma\tnet/minecraft/class_3
                """);

        Map<String, byte[]> remapped = GameClassRemap.apply(mappings, jar, List.of());

        MethodInsnNode call = onlyMethodCall(remapped.get(LEAF_INTERMEDIARY));
        assertEquals(LEAF_INTERMEDIARY, call.owner,
                "接收方自己声明了该成员：owner 不许被挪到父类上（那会把覆写打散）");
    }

    private static String runApply(Path mappings, Path jar) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            GameClassRemap.apply(mappings, jar, List.of());
        } finally {
            System.setOut(original);
        }
        return captured.toString(StandardCharsets.UTF_8);
    }

    /** 这条引用能不能解析：owner 自己、或它的父链上，有没有一条 {@code (name, desc)}。 */
    private static boolean resolves(Map<String, byte[]> classes, String owner, String name, String descriptor) {
        List<String> pending = new ArrayList<>(List.of(owner));
        List<String> seen = new ArrayList<>();
        while (!pending.isEmpty()) {
            String current = pending.remove(0);
            if (seen.contains(current)) {
                continue;
            }
            seen.add(current);
            byte[] bytes = classes.get(current);
            if (bytes == null) {
                continue;
            }
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
            for (MethodNode method : node.methods) {
                if (method.name.equals(name) && method.desc.equals(descriptor)) {
                    return true;
                }
            }
            if (node.superName != null) {
                pending.add(node.superName);
            }
            pending.addAll(node.interfaces);
        }
        return false;
    }

    private static MethodInsnNode onlyMethodCall(byte[] bytes) {
        assertTrue(bytes != null, "产出里没有这个类");
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        List<MethodInsnNode> calls = new ArrayList<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (instruction instanceof MethodInsnNode call) {
                    calls.add(call);
                }
            }
        }
        assertEquals(1, calls.size(), "夹具里本来就只有一条方法引用");
        return calls.get(0);
    }

    private static byte[] emptyType(String name, String superName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] declaring(String name, String superName, String memberName, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        declareVoid(writer, memberName);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] declaringAndCalling(String name, String superName, String memberName, String descriptor,
            String calledName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        declareVoid(writer, memberName);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", VOID, null, null);
        tick.visitCode();
        tick.visitMethodInsn(Opcodes.INVOKESTATIC, name, calledName, descriptor, false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void declareVoid(ClassWriter writer, String memberName) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, memberName, VOID, null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static byte[] caller(String name, String superName, String owner, String memberName, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", VOID, null, null);
        tick.visitCode();
        tick.visitMethodInsn(Opcodes.INVOKESTATIC, owner, memberName, descriptor, false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path table(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    private static Path jar(Path file, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(file.getParent());
        Map<String, byte[]> ordered = new LinkedHashMap<>(entries);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (Map.Entry<String, byte[]> entry : ordered.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
        return file;
    }
}
