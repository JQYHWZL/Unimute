package dev.unimute.inject.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.patch.ForgePatchMembers;
import dev.unimute.host.patch.ProgrammaticDonors;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/**
 * 字段层的 REPLACE：换的是<b>声明</b>，不是往类里再加一个槽。
 *
 * <p>字段没有指令可比，所以「体的字节是 donor 的字节」这一条在字段上落到三样东西：访问标志、泛型签名、
 * 常量值。用例逐条钉住这三样里真实会发生的那一样（访问标志），并且钉住三件不许的事：替换一个不存在的字段
 * 变成追加、同一份字节替换两遍、台账把 REPLACE 记成 APPEND。
 */
class PatchedFieldReplaceTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String ORB = "net/minecraft/class_1303";
    private static final String FIELD = "field_6159";
    private static final String FIELD_DESCRIPTOR = "I";

    @Test
    void aReplaceRowRewritesTheDeclarationOnTheRealClass() throws IOException {
        byte[] vanilla = vanillaBytes(ORB);
        FieldNode before = field(parse(vanilla), FIELD);
        assertEquals(Opcodes.ACC_PRIVATE, before.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED),
                "前置：原版那条是 private，否则这条用例证明的是别的东西");

        ClassPatchAppender.Result result = ForgeVanillaPatchTable.applyTo(ORB, vanilla,
                label -> ProgrammaticDonors.bytes(label).orElse(null));

        assertTrue(result.applied(), "替换没落上：" + result.code() + " " + result.detail());
        ClassNode after = parse(result.bytes());
        FieldNode replaced = field(after, FIELD);
        assertEquals(Opcodes.ACC_PUBLIC, replaced.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED),
                "访问标志必须换成 donor 那份（public）；private 那条不许还在");
        assertEquals(FIELD_DESCRIPTOR, replaced.desc, "描述符不许被换掉");
        assertEquals(parse(vanilla).fields.size(), after.fields.size(),
                "替换不是新增：字段表条数必须与原版一致，多一条就是 append");
        assertEquals(1, countFieldsNamed(after, FIELD), "同一个名字不许出现两条");
    }

    @Test
    void replacingAMissingFieldFailsOnOurOwnTableDataInsteadOfAppendingOne() {
        byte[] target = classWithFields("other", "I");
        byte[] donor = classWithFields(FIELD, FIELD_DESCRIPTOR);

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> ClassPatchAppender.apply(target, donor,
                        List.of(new ClassPatchAppender.Member(FIELD, FIELD_DESCRIPTOR,
                                ClassPatchAppender.Mode.REPLACE))));

        // 表说要 REPLACE 而目标没有这条：是我们表里的数据错，不该变成玩家可见的拒绝码。
        assertTrue(refused.getMessage().contains("action=REPLACE"),
                "要点名这条表行的动作：" + refused.getMessage());
        assertTrue(refused.getMessage().contains(FIELD + " descriptor=" + FIELD_DESCRIPTOR),
                "要点名名字与描述符：" + refused.getMessage());
        assertTrue(refused.getMessage().contains("替换与新增是两件事"),
                "要说明为什么不追加：" + refused.getMessage());
    }

    @Test
    void replaceIsIdempotent() throws IOException {
        byte[] vanilla = vanillaBytes(ORB);
        ClassPatchAppender.Result first = ForgeVanillaPatchTable.applyTo(ORB, vanilla,
                label -> ProgrammaticDonors.bytes(label).orElse(null));
        assertTrue(first.applied(), first.detail());

        ClassPatchAppender.Result second = ForgeVanillaPatchTable.applyTo(ORB, first.bytes(),
                label -> ProgrammaticDonors.bytes(label).orElse(null));

        assertFalse(second.applied(), "同一份字节替换两遍不该再动它");
        assertTrue(second.skipped(), second.detail());
        assertEquals(1, countFieldsNamed(parse(first.bytes()), FIELD));
    }

    @Test
    void theLedgerRecordsReplaceWithItsOwnAction() throws IOException {
        byte[] vanilla = vanillaBytes(ORB);
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream stdout = System.out;
        byte[] patched;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            patched = new ForgePatchMembers(label -> ProgrammaticDonors.bytes(label).orElse(null))
                    .patch(ORB, vanilla);
        } finally {
            System.setOut(stdout);
        }
        assertNotNull(patched);

        List<String> lines = captured.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith(dev.unimute.failure.LedgerCodes.PATCHED_FIELD_APPLIED + " "))
                .toList();
        assertEquals(1, lines.size(), "换了一个字段就记一行，实得：" + lines);
        String line = lines.get(0);
        assertTrue(line.contains("class=net.minecraft.class_1303#" + FIELD + "(" + FIELD_DESCRIPTOR + ")"), line);
        assertTrue(line.contains("action=REPLACE"),
                "替换必须记成 REPLACE，与 APPEND 分开：" + line);
        assertTrue(line.contains("source=" + ProgrammaticDonors.EXPERIENCE_ORB_EXPERIENCE), line);
    }

    // ---------------------------------------------------------------- 夹具

    private static byte[] vanillaBytes(String internalName) throws IOException {
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            try (InputStream stream = jar.getInputStream(jar.getEntry(internalName + ".class"))) {
                return stream.readAllBytes();
            }
        }
    }

    private static byte[] classWithFields(String... namesAndDescriptors) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "dev/unimute/inject/patch/ReplaceFixture", null, "java/lang/Object", null);
        for (int index = 0; index < namesAndDescriptors.length; index += 2) {
            writer.visitField(Opcodes.ACC_PRIVATE, namesAndDescriptors[index], namesAndDescriptors[index + 1],
                    null, null).visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static ClassNode parse(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static FieldNode field(ClassNode node, String name) {
        return node.fields.stream()
                .filter(candidate -> name.equals(candidate.name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("字段不存在：" + name + "，实有字段表 "
                        + node.fields.stream().map(existing -> existing.name + existing.desc).toList()));
    }

    private static int countFieldsNamed(ClassNode node, String name) {
        return (int) node.fields.stream().filter(candidate -> name.equals(candidate.name)).count();
    }
}
