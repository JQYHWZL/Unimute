package dev.unimute.inject.patch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * 字段层 tier B：表里标成 {@link ForgeVanillaPatchTable.Kind#PATCHED_FIELD} 的字段，能真的长到原版类上。
 *
 * <p>这一档的判据与其它两档不同：字段没有体可搬，唯一能核的是「名字 + 描述符 + 访问标志」，
 * 所以用例逐条钉住这三样，以及三个**不许**的形态：同一字段落两遍、同名不同描述符被当成同一个字段、
 * 字段行里混进方法。
 */
class PatchedFieldTierBTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String PLAYER = "net/minecraft/class_1657";
    private static final String FIELD = "forcedPose";
    private static final String FIELD_DESCRIPTOR = "Lnet/minecraft/class_4050;";

    @Test
    void aTableFieldPatchLandsOnTheRealVanillaClass() throws IOException {
        byte[] vanilla = vanillaBytes(PLAYER);
        ClassNode before = parse(vanilla);

        ClassPatchAppender.Result result = ForgeVanillaPatchTable.applyTo(PLAYER, vanilla,
                label -> ProgrammaticDonors.bytes(label).orElse(null));

        assertTrue(result.applied(), "字段没落上：" + result.code() + " " + result.detail());
        ClassNode after = parse(result.bytes());
        FieldNode landed = field(after, FIELD);
        assertEquals(FIELD_DESCRIPTOR, landed.desc, "描述符必须逐字一致，不许按名字落一个别的类型");
        assertEquals(Opcodes.ACC_PRIVATE, landed.access & Opcodes.ACC_PRIVATE, "访问标志照上游那份抄");
        assertEquals(0, landed.access & Opcodes.ACC_STATIC, "上游那条是实例字段，落地也该是实例字段");
        assertEquals(before.fields.size() + 1, after.fields.size(), "只许多这一个字段");
        assertEquals(before.methods.size(), after.methods.size(), "字段行不许改方法表");
    }

    @Test
    void theSameFieldTwiceIsAnExplicitSkipRatherThanASecondCopy() throws IOException {
        byte[] vanilla = vanillaBytes(PLAYER);
        ClassPatchAppender.Result first = ForgeVanillaPatchTable.applyTo(PLAYER, vanilla,
                label -> ProgrammaticDonors.bytes(label).orElse(null));
        assertTrue(first.applied(), first.detail());

        ClassPatchAppender.Result second = ForgeVanillaPatchTable.applyTo(PLAYER, first.bytes(),
                label -> ProgrammaticDonors.bytes(label).orElse(null));

        assertFalse(second.applied(), "同一份字节过两遍不该再追加一份字段");
        assertTrue(second.skipped(), "要给出显式的「已经是补丁后形态」，不许当成成功：" + second.detail());
        assertTrue(second.detail().contains("已经是补丁后的形态"), second.detail());
        assertEquals(1, countFieldsNamed(parse(first.bytes()), FIELD), "重复成员就是 ClassFormatError");
    }

    @Test
    void theSameNameWithAnotherDescriptorIsAnotherField() {
        byte[] target = classWithInstanceField("forcedPose", "I");
        byte[] donor = classWithInstanceField("forcedPose", FIELD_DESCRIPTOR);

        ClassPatchAppender.Result applied = ClassPatchAppender.apply(target, donor,
                List.of(new ClassPatchAppender.Member("forcedPose", FIELD_DESCRIPTOR)));

        assertTrue(applied.applied(), "目标类里那条 forcedPose 是 I，不是我们要的引用形态，必须照落："
                + applied.detail());
        ClassNode patched = parse(applied.bytes());
        assertEquals(2, countFieldsNamed(patched, "forcedPose"),
                "目标类原有的那条必须还在（说明它是被区分的另一条，而不是被当成同一个）");
        assertEquals(FIELD_DESCRIPTOR, fieldMatching(patched, "forcedPose", FIELD_DESCRIPTOR).desc);

        ClassPatchAppender.Result refused = ClassPatchAppender.apply(target, donor,
                List.of(new ClassPatchAppender.Member("forcedPose", "I")));
        assertFalse(refused.applied(), "donor 里没有 forcedPose I，按名字匹配就会错落成那条引用字段");
        assertEquals(dev.unimute.inject.LedgerCodes.CLIENT_RENDER_TYPE_PATCH_ABSENT, refused.code());
        assertTrue(refused.detail().contains("forcedPoseI"), refused.detail());
    }

    @Test
    void aFieldRowRefusesMethodMembers() {
        ClassPatchAppender.Member method = new ClassPatchAppender.Member("setForcedPose",
                "(Lnet/minecraft/class_4050;)V");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> new ForgeVanillaPatchTable.Entry(PLAYER, "net.minecraft.world.entity.player.Player",
                        ProgrammaticDonors.PLAYER_FORCED_POSE, List.of(method),
                        ForgeVanillaPatchTable.Kind.PATCHED_FIELD, PLAYER, "上游证据", "原版证据"));

        assertTrue(refused.getMessage().contains("标成字段补丁"),
                "字段行里混进方法要在建表时就失败：" + refused.getMessage());
    }

    @Test
    void theHostPathRefusesWhenTheFieldDonorIsNotBundled() throws IOException {
        ForgePatchMembers patch = new ForgePatchMembers(label -> null);

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> patch.patch(PLAYER, vanillaBytes(PLAYER)));

        assertTrue(refused.getMessage().contains(
                        dev.unimute.host.StaticMemberPatch.CLIENT_RENDER_TYPE_PATCH_ABSENT),
                "来源没装配时必须带码，不许当成「这一行不用补」：" + refused.getMessage());
    }

    @Test
    void everyAssembledFieldGetsOneLedgerLine() throws IOException {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream stdout = System.out;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            new ForgePatchMembers(label -> ProgrammaticDonors.bytes(label).orElse(null))
                    .patch(PLAYER, vanillaBytes(PLAYER));
        } finally {
            System.setOut(stdout);
        }

        List<String> lines = captured.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith(dev.unimute.failure.LedgerCodes.PATCHED_FIELD_APPLIED + " "))
                .toList();
        assertEquals(1, lines.size(), "每装配一个字段记一行，实得：" + lines);
        String line = lines.get(0);
        assertTrue(line.contains("class=net.minecraft.class_1657#" + FIELD + "(" + FIELD_DESCRIPTOR + ")"),
                "detail 必须点名 类#字段(描述符)：" + line);
        assertTrue(line.contains("action=APPEND"), line);
        assertTrue(line.contains("row=net/minecraft/class_1657"), line);
        assertTrue(line.contains("source=" + ProgrammaticDonors.PLAYER_FORCED_POSE), "来源行要点名：" + line);
    }

    @Test
    void theLedgerStaysSilentWhenNothingWasAppended() throws IOException {
        byte[] vanilla = vanillaBytes(PLAYER);
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream stdout = System.out;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            ForgePatchMembers.announceFields(PLAYER, vanilla, vanilla);
        } finally {
            System.setOut(stdout);
        }

        assertEquals("", captured.toString(StandardCharsets.UTF_8).trim(),
                "字节没变就不许记「装了一个字段」——台账只认真发生的差集");
    }

    @Test
    void twoRowsForOneClassBothLandInsteadOfOnlyTheFirstRow() {
        byte[] target = classWithInstanceFields();
        ForgeVanillaPatchTable.Entry first = syntheticRow("donor/A", new ClassPatchAppender.Member("alpha", "I"));
        ForgeVanillaPatchTable.Entry second = syntheticRow("donor/B", new ClassPatchAppender.Member("beta", "J"));
        byte[] donorA = classWithInstanceFields("alpha", "I");
        byte[] donorB = classWithInstanceFields("beta", "J");

        ClassPatchAppender.Result result = ForgeVanillaPatchTable.applyRows(List.of(first, second), target,
                label -> "donor/A".equals(label) ? donorA : donorB);

        assertTrue(result.applied(), result.detail());
        List<String> landed = parse(result.bytes()).fields.stream().map(field -> field.name).toList();
        assertEquals(List.of("alpha", "beta"), landed,
                "两行的成员必须都装上——只取第一行就是「静默少做」：" + landed);
    }

    @Test
    void twoRowsClaimingTheSameMemberFailInsteadOfFirstWriterWins() {
        byte[] target = classWithInstanceFields();
        ForgeVanillaPatchTable.Entry first = syntheticRow("donor/A", new ClassPatchAppender.Member("alpha", "I"));
        ForgeVanillaPatchTable.Entry second = syntheticRow("donor/B", new ClassPatchAppender.Member("alpha", "I"));
        byte[] donorA = classWithInstanceFields("alpha", "I");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> ForgeVanillaPatchTable.applyRows(List.of(first, second), target, label -> donorA));

        assertTrue(refused.getMessage().contains("alphaI"), "要点名撞的成员：" + refused.getMessage());
        assertTrue(refused.getMessage().contains("先到者胜"), "要说明为什么不是先到者胜：" + refused.getMessage());
    }

    @Test
    void appendedFieldOrderDoesNotDependOnTheTableOrder() {
        byte[] target = classWithInstanceFields();
        byte[] donor = classWithInstanceFields("zeta", "Z", "alpha", "J");
        ClassPatchAppender.Member alpha = new ClassPatchAppender.Member("alpha", "J");
        ClassPatchAppender.Member zeta = new ClassPatchAppender.Member("zeta", "Z");

        byte[] ascending = ClassPatchAppender.apply(target, donor, List.of(alpha, zeta)).bytes();
        byte[] descending = ClassPatchAppender.apply(target, donor, List.of(zeta, alpha)).bytes();

        assertArrayEquals(ascending, descending,
                "字段落序只由「名字 + 描述符」决定：表里两行互换这种排版改动不许改字节");
        List<String> landed = parse(ascending).fields.stream().map(field -> field.name).toList();
        assertEquals(List.of("alpha", "zeta"), landed, "字段按名字排序追加，实得：" + landed);
    }

    // ---------------------------------------------------------------- 夹具

    private static byte[] vanillaBytes(String internalName) throws IOException {
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            try (InputStream stream = jar.getInputStream(jar.getEntry(internalName + ".class"))) {
                return stream.readAllBytes();
            }
        }
    }

    /** 合成一行：用于「同一个目标类两行」的装配判据，不进真实表。 */
    private static ForgeVanillaPatchTable.Entry syntheticRow(String donor, ClassPatchAppender.Member member) {
        return new ForgeVanillaPatchTable.Entry("dev/unimute/inject/patch/FieldFixture", "fixture", donor,
                List.of(member), ForgeVanillaPatchTable.Kind.PATCHED_FIELD,
                "dev/unimute/inject/patch/FieldFixture", "上游证据", "原版证据");
    }

    private static byte[] classWithInstanceField(String name, String descriptor) {
        return classWithInstanceFields(name, descriptor);
    }

    /** 夹具类：按「名字, 描述符」成对给出实例字段，顺序原样写进类里。 */
    private static byte[] classWithInstanceFields(String... namesAndDescriptors) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        String internal = "dev/unimute/inject/patch/FieldFixture";
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object", null);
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

    private static FieldNode fieldMatching(ClassNode node, String name, String descriptor) {
        return node.fields.stream()
                .filter(candidate -> name.equals(candidate.name) && descriptor.equals(candidate.desc))
                .findFirst()
                .orElseThrow(() -> new AssertionError("没有 " + name + descriptor + "，实有字段表 "
                        + node.fields.stream().map(existing -> existing.name + existing.desc).toList()));
    }

    private static int countFieldsNamed(ClassNode node, String name) {
        return (int) node.fields.stream().filter(candidate -> name.equals(candidate.name)).count();
    }
}
