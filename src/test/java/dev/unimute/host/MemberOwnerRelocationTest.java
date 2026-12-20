package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.HostCodes;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 归位判据的三条边界：**owner 自己声明 → 不动；父链恰好一处 → owner 与名字一起挪；零处/多处 → 不猜并留痕**。
 *
 * <p>为什么这组用例必须能在「把 pass 接进整份重写之前」就是绿的：它验的是判据本身，不是接线。
 * 判据在这组里绿了、接线在另一组里绿了，两件事才各自成立——上一版的坏法正是把两者搅在一起：
 * 遍历里就地拼 owner 的字符串，接线看起来通、写出去的字节里 owner 是垃圾，症状在运行期才出现。
 *
 * <p>合成输入只造最短的形状：一层继承、一条指令。这组用例不碰真实 jar，也不读映射表——
 * {@code officialNames} 直接给（它就是「映射表 official 栏」的那张反查表）。
 */
class MemberOwnerRelocationTest {

    private static final String ROOT = "net/minecraft/class_1";

    private static final String MIDDLE = "net/minecraft/class_2";

    private static final String LEAF = "net/minecraft/class_3";

    private static final String OBJECT = "java/lang/Object";

    private static final String VOID = "()V";

    @Test
    void parentChainWithOneDeclarationMovesOwnerAndNameTogether() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        // 声明只在最上面那一层：子类与中间层都没有它——javac 对继承来的静态成员写「限定类型 owner」就是这种形态。
        classes.put(ROOT, declaring(ROOT, OBJECT, "method_7", VOID));
        classes.put(MIDDLE, emptyType(MIDDLE, ROOT));
        // 引用里留下的名字是混淆名 a（整份重写没覆盖到它），owner 是接收方子类。
        classes.put(LEAF, methodCaller(LEAF, MIDDLE, LEAF, "a", VOID));

        Map<String, byte[]> relocated =
                pass(classes, ROOT, "method_7", VOID, "a");

        MethodInsnNode call = onlyMethodCall(relocated.get(LEAF));
        assertEquals(ROOT, call.owner, "owner 必须挪到声明类上，否则注册期沿父链找不到这个名字");
        assertEquals("method_7", call.name, "名字必须跟着一起挪；只挪 owner 就是这次事故的原始形态");
        assertEquals(classes.get(MIDDLE), relocated.get(MIDDLE), "中间层没有这条引用，字节不该被动过");
    }

    @Test
    void ownerDeclaringTheMemberItselfIsNeverMoved() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        // 父链上那条声明在 official 栏里也叫 a：只按「描述符 + official 名」看，它「像」这条引用要找的成员。
        classes.put(ROOT, declaring(ROOT, OBJECT, "method_7", VOID));
        // 但接收方自己声明了 (a, ()V) —— 判据一：不许挪，否则会把覆写打散。
        classes.put(LEAF, declaringAndCalling(LEAF, ROOT, "a", VOID, "a"));

        Map<String, byte[]> relocated =
                pass(classes, ROOT, "method_7", VOID, "a");

        MethodInsnNode call = onlyMethodCall(relocated.get(LEAF));
        assertEquals(LEAF, call.owner, "接收方自己声明了该成员：owner 不许挪");
        assertEquals("a", call.name, "接收方自己声明了该成员：名字不许换");
        assertEquals(classes.get(LEAF), relocated.get(LEAF), "判据一的结局是「字节一个比特都不变」");
    }

    @Test
    void multipleDeclarationsWithTheSameDescriptorAreNotGuessed() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        classes.put(ROOT, declaring(ROOT, OBJECT, "method_2", VOID));
        // 中间层也声明了一条同描述符的成员：两处都可能是目标，判据三要求「不许猜」。
        classes.put(MIDDLE, declaring(MIDDLE, ROOT, "method_3", VOID));
        classes.put(LEAF, methodCaller(LEAF, MIDDLE, LEAF, "a", VOID));

        String trace = run(classes, officialNames(ROOT, "method_2", VOID, "a", MIDDLE, "method_3", VOID, "a"));

        assertTrue(trace.contains("reason=MULTIPLE_DECLARED"), "多处必须留痕并说清理由: " + trace);
        assertTrue(trace.contains("code=" + HostCodes.MEMBER_OWNER_RELOCATION_ABSTAINED),
                "留痕要带码（裸文本在报表里会被算成未登记码）: " + trace);
        assertTrue(trace.contains("owner=" + LEAF) && trace.contains("name=a"),
                "留痕要能定位到那一处引用: " + trace);
    }

    @Test
    void noDeclarationOnACompleteChainIsNotGuessed() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        classes.put(ROOT, emptyType(ROOT, OBJECT));
        classes.put(LEAF, methodCaller(LEAF, ROOT, LEAF, "a", VOID));

        String trace = run(classes, Map.of());

        assertTrue(trace.contains("reason=NONE_DECLARED"),
                "父链看全了、零处声明 ⇒ 这条引用在运行期解析不了，必须留痕: " + trace);
        assertTrue(trace.contains("code=" + HostCodes.MEMBER_OWNER_RELOCATION_ABSTAINED), trace);
    }

    @Test
    void truncatedChainIsNotReportedAsBroken() {
        // ROOT 的父类不在我们手上（真实的 java/lang/Object、库类就是这样）：这不是「零处」，是「看不到」。
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(ROOT, emptyType(ROOT, OBJECT));
        classes.put(LEAF, methodCaller(LEAF, ROOT, LEAF, "ordinal", "()I"));

        String trace = run(classes, Map.of());

        assertTrue(trace.contains("CHAIN_TRUNCATED=1"), "父链没看全的形态要单独计数: " + trace);
        assertFalse(trace.contains("code=" + HostCodes.MEMBER_OWNER_RELOCATION_ABSTAINED),
                "枚举的 ordinal() 这类继承成员，声明就在看不到的那一层：不是缺陷，不许进留痕: " + trace);
    }

    @Test
    void declarationWhoseOfficialNameDiffersIsNotMoved() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        classes.put(ROOT, declaring(ROOT, OBJECT, "method_7", VOID));
        // 父链上恰好一处 ()V 声明，但它在 official 栏里叫 zz、不叫 a：它不是这条引用要找的成员
        // （真声明在看不到的那一层）。硬挪会把一处合法调用静默改成另一个方法。
        classes.put(LEAF, methodCaller(LEAF, ROOT, LEAF, "a", VOID));

        Map<String, byte[]> relocated =
                pass(classes, ROOT, "method_7", VOID, "zz");

        MethodInsnNode call = onlyMethodCall(relocated.get(LEAF));
        assertEquals(LEAF, call.owner, "official 栏对不上 ⇒ 不许挪");
        assertEquals("a", call.name, "official 栏对不上 ⇒ 名字也不许换");
    }

    @Test
    void staticFieldReferenceOnTheParentChainMovesWithItsName() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        classes.put(ROOT, fieldHolder(ROOT, OBJECT, "field_3", "I"));
        classes.put(LEAF, fieldReader(LEAF, ROOT, LEAF, "b", "I"));

        Map<String, byte[]> relocated =
                pass(classes, ROOT, "field_3", "I", "b");

        FieldInsnNode field = onlyFieldInstruction(relocated.get(LEAF));
        assertEquals(ROOT, field.owner, "字段引用同样按声明类归位");
        assertEquals("field_3", field.name, "字段名跟着 owner 一起挪");
    }

    @Test
    void constructorCallIsNeverMoved() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBJECT, emptyType(OBJECT, null));
        classes.put(ROOT, declaring(ROOT, OBJECT, "<init>", VOID));
        classes.put(LEAF, methodCaller(LEAF, ROOT, LEAF, "<init>", VOID, Opcodes.INVOKESPECIAL));

        Map<String, byte[]> relocated =
                pass(classes, ROOT, "<init>", VOID, "<init>");

        MethodInsnNode call = onlyMethodCall(relocated.get(LEAF));
        assertEquals(LEAF, call.owner,
                "构造器/super 调用把 owner 沿链上移会跳过中间覆写——那是语义改变，不是改名，一律不动");
    }


    /** 跑一遍归位：{@code officialNames} 的平铺四元组直接给。 */
    private static Map<String, byte[]> pass(Map<String, byte[]> classes, String... groups) {
        return MemberOwnerRelocation.apply(classes, asTable(officialNames(groups)));
    }

    private static String run(Map<String, byte[]> classes, Map<String, String> officialNames) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            MemberOwnerRelocation.apply(classes, asTable(officialNames));
        } finally {
            System.setOut(original);
        }
        return captured.toString(StandardCharsets.UTF_8);
    }

    /** 平铺形式：{@code 声明类, 成员名, 描述符, official 名} 四元一组，可重复。 */
    private static Map<String, String> officialNames(String... groups) {
        Map<String, String> flat = new LinkedHashMap<>();
        for (int index = 0; index < groups.length; index += 4) {
            flat.put(groups[index] + '|' + groups[index + 1] + '|' + groups[index + 2], groups[index + 3]);
        }
        return flat;
    }

    /** 平铺表 → pass 真正吃的「候选键 → 描述符 → official 名」。 */
    private static Map<MemberOwnerRelocation.Coordinate, Map<String, String>> asTable(Map<String, String> flat) {
        Map<MemberOwnerRelocation.Coordinate, Map<String, String>> table = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : flat.entrySet()) {
            String[] parts = entry.getKey().split("\\|");
            table.computeIfAbsent(MemberOwnerRelocation.coordinate(parts[0], parts[1]), key -> new LinkedHashMap<>())
                    .put(parts[2], entry.getValue());
        }
        return table;
    }

    private static byte[] emptyType(String name, String superName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一个类，声明一条 {@code public static 名字 + 描述符}；body 就是 return。 */
    private static byte[] declaring(String name, String superName, String memberName, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        if (VOID.equals(descriptor)) {
            declareVoid(writer, memberName);
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一个类，既声明 {@code memberName}，又在 {@code tick()} 里调用自己的 {@code calledName}。 */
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

    /** 一个类，{@code tick()} 里只有一条方法引用。 */
    private static byte[] methodCaller(String name, String superName, String owner, String memberName,
            String descriptor) {
        return methodCaller(name, superName, owner, memberName, descriptor, Opcodes.INVOKESTATIC);
    }

    private static byte[] methodCaller(String name, String superName, String owner, String memberName,
            String descriptor, int opcode) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", VOID, null, null);
        tick.visitCode();
        tick.visitMethodInsn(opcode, owner, memberName, descriptor, false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] fieldHolder(String name, String superName, String fieldName, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, fieldName, descriptor, null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] fieldReader(String name, String superName, String owner, String fieldName,
            String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", VOID, null, null);
        tick.visitCode();
        tick.visitFieldInsn(Opcodes.GETSTATIC, owner, fieldName, descriptor);
        tick.visitInsn(Opcodes.POP);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static MethodInsnNode onlyMethodCall(byte[] bytes) {
        List<MethodInsnNode> calls = new ArrayList<>();
        for (AbstractInsnNode instruction : tickInstructions(bytes)) {
            if (instruction instanceof MethodInsnNode call) {
                calls.add(call);
            }
        }
        assertEquals(1, calls.size(), "用例自己的夹具里就该只有一条方法引用");
        return calls.get(0);
    }

    private static FieldInsnNode onlyFieldInstruction(byte[] bytes) {
        List<FieldInsnNode> fields = new ArrayList<>();
        for (AbstractInsnNode instruction : tickInstructions(bytes)) {
            if (instruction instanceof FieldInsnNode field) {
                fields.add(field);
            }
        }
        assertEquals(1, fields.size(), "用例自己的夹具里就该只有一条字段引用");
        return fields.get(0);
    }

    private static List<AbstractInsnNode> tickInstructions(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if ("tick".equals(method.name)) {
                return List.of(method.instructions.toArray());
            }
        }
        throw new IllegalStateException("夹具里没有 tick()：这条用例的字节不是它以为的那一份");
    }
}
