package dev.unimute.inject.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@link ForgeVanillaPatchTable}：每一行的「原版字节里确实没有这个成员」必须在真实原版字节上重核一遍。
 *
 * <p>这条用例存在的理由只有一个：**表里的宿主名写错、或者成员其实原版就有，都不会在写表的时候报错。**
 * 前者取到不相干的类（交接文档里 {@code class_1797} 就是 {@code ItemCooldowns$CooldownInstance}，
 * 真正的 {@code Item} 是 {@code class_1792}），后者会让补丁往类里塞重复成员、JVM 直接
 * {@code ClassFormatError}。两种都只有拿真字节逐行问才会显形。
 */
class ForgeVanillaPatchTableTest {

    /** 与表里证据行写死的同一份字节：换 jar 就得重核整张表。 */
    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";

    @Test
    void everyMemberIsAbsentFromTheRealVanillaBytes() throws IOException {
        List<String> problems = new ArrayList<>();
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
                ClassNode target = readEntry(jar, entry, problems);
                if (target == null) {
                    continue;
                }
                for (ClassPatchAppender.Member member : entry.members()) {
                    String key = member.name() + member.descriptor();
                    boolean present = declares(target, member);
                    // 两种落法的断言方向相反，混成一条会给「替换实现」那一档挂上一条它必然违反的期望：
                    // APPEND 要求原版没有（有就是重复成员），REPLACE 要求原版**有**（没有就无从替换）。
                    if (member.mode() == ClassPatchAppender.Mode.APPEND && present) {
                        problems.add(entry.targetClass() + " 原版里已经有 " + key
                                + "：这一行补上去就是重复成员，JVM 会以 ClassFormatError 拒绝整份字节");
                    }
                    if (member.mode() == ClassPatchAppender.Mode.REPLACE && !present) {
                        problems.add(entry.targetClass() + " 原版里没有 " + key
                                + "：标成「改实现」的成员必须在原版字节里存在，否则改的是空气");
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void vanillaJarIsTheOneTheEvidenceLinesCite() throws IOException {
        // 证据行里写的 sha 前缀必须还对得上：换了字节却留着旧证据，等于拿别人的结论当自己的。
        try (InputStream stream = java.nio.file.Files.newInputStream(java.nio.file.Path.of(VANILLA_JAR))) {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = stream.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format("%02x", b));
            }
            assertTrue(hex.toString().startsWith("34d604be01282a22"),
                    "原版 jar 的 sha256 变了（现在 " + hex.substring(0, 16) + "…），"
                            + "表里四条证据行的核对结论全部作废，必须重跑一遍再改证据行");
        } catch (java.security.NoSuchAlgorithmException missing) {
            throw new AssertionError("JDK 必须提供 SHA-256", missing);
        }
    }

    @Test
    void interfaceDefaultEntriesNameTheirDeclaringInterface() {
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            if (entry.kind() != ForgeVanillaPatchTable.Kind.INTERFACE_DEFAULT) {
                assertTrue(entry.declaredBy().equals(entry.targetClass()),
                        entry.targetClass() + " 标成类上补丁，却把声明方写成 " + entry.declaredBy());
                continue;
            }
            assertTrue(entry.declaredBy().startsWith("net/minecraftforge/"),
                    entry.targetClass() + " 标成接口 default，声明方必须是 Forge 的那个接口，实际写的是 "
                            + entry.declaredBy() + "——写成目标类本身就是把「接口 default」记成「类上补丁」");
            assertFalse(entry.declaredBy().equals(entry.targetClass()),
                    entry.targetClass() + " 标成接口 default，声明方却就是它自己");
        }
    }

    @Test
    void everyEntryCarriesBothEvidenceLines() {
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            assertFalse(entry.upstreamEvidence().isBlank(), entry.targetClass() + " 缺上游补丁段证据");
            assertFalse(entry.vanillaEvidence().isBlank(), entry.targetClass() + " 缺原版缺席证据");
        }
    }

    /**
     * 唯一性键是「目标类 + 声明接口」，排序键同改。
     *
     * <p>旧断言是「一个目标类只能有一行」，它挡住了真事：{@code ItemStack} 同时实现
     * {@code ICapabilityProvider} 与 {@code IForgeItemStack}，两族成员表达不了第二族
     * （{@code getBurnTime} 声明在后者）。硬合成一行只会让 {@code declaredBy} 这一栏说谎。
     */
    @Test
    void entriesAreSortedByTargetAndDeclaredByAndThePairIsUnique() {
        List<String> keys = new ArrayList<>();
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            keys.add(entry.targetClass() + " | " + entry.declaredBy());
        }
        List<String> sorted = new ArrayList<>(new LinkedHashSet<>(keys));
        sorted.sort(String::compareTo);
        assertEquals(sorted, keys, "表按「目标类 + 声明接口」排序，且这一对只能出现一次");
    }

    /**
     * 反例：同一个目标类下，同一个「名字 + 描述符」的成员不许跨两行出现。
     *
     * <p>没有这一条，唯一性键放宽之后可以靠**拆行**躲开：把同一个成员拆成两行、声明成两个接口，
     * 每行各自合法，装配到同一个类上却追加两遍。
     */
    @Test
    void theSameMemberMayNotAppearAcrossTwoRowsOfOneTarget() {
        ClassPatchAppender.Member member = new ClassPatchAppender.Member("getBurnTime", "()I");
        ForgeVanillaPatchTable.Entry first = new ForgeVanillaPatchTable.Entry(
                "net/minecraft/class_1799", "getBurnTime", "dev/unimute/patch/donor/X", List.of(member),
                ForgeVanillaPatchTable.Kind.INTERFACE_DEFAULT,
                "net/minecraftforge/common/extensions/IForgeItemStack", "上游证据", "原版证据");
        ForgeVanillaPatchTable.Entry second = new ForgeVanillaPatchTable.Entry(
                "net/minecraft/class_1799", "getBurnTime", "dev/unimute/patch/donor/Y", List.of(member),
                ForgeVanillaPatchTable.Kind.INTERFACE_DEFAULT,
                "net/minecraftforge/common/extensions/IForgeItem", "上游证据", "原版证据");
        List<String> problems = ForgeVanillaPatchTable.duplicateMemberProblems(List.of(first, second));
        assertEquals(1, problems.size(), "跨行重复必须被点名: " + problems);
        assertTrue(problems.get(0).contains("getBurnTime()I"), problems.get(0));

        // 正例：真表不许有这个问题（判据不是只在假数据上成立）。
        assertEquals(List.of(), ForgeVanillaPatchTable.duplicateMemberProblems(ForgeVanillaPatchTable.entries()));
    }

    @Test
    void lookupOfAnUnlistedClassReturnsEmptyRatherThanGuessing() {
        assertTrue(ForgeVanillaPatchTable.membersOf("net/minecraft/class_999999").isEmpty());
        assertEquals(1, ForgeVanillaPatchTable.membersOf("net/minecraft/class_1792").size());
    }

    @Test
    void blankEvidenceIsRefusedAtConstruction() {
        ClassPatchAppender.Member member = new ClassPatchAppender.Member("x", "()V");
        IllegalArgumentException blankUpstream = assertThrows(IllegalArgumentException.class,
                () -> new ForgeVanillaPatchTable.Entry("net/minecraft/class_1", "x", "dev/unimute/patch/donor/X",
                        List.of(member), ForgeVanillaPatchTable.Kind.INTERFACE_DEFAULT,
                        "net/minecraftforge/common/extensions/IForgeItem", " ", "证据"));
        assertTrue(blankUpstream.getMessage().contains("upstreamEvidence"), blankUpstream.getMessage());

        IllegalArgumentException noMembers = assertThrows(IllegalArgumentException.class,
                () -> new ForgeVanillaPatchTable.Entry("net/minecraft/class_1", "x", "dev/unimute/patch/donor/X",
                        List.of(), ForgeVanillaPatchTable.Kind.INTERFACE_DEFAULT,
                        "net/minecraftforge/common/extensions/IForgeItem", "证据", "证据"));
        assertTrue(noMembers.getMessage().contains("没有任何成员"), noMembers.getMessage());

        IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class,
                () -> new ForgeVanillaPatchTable.Entry("net/minecraft/class_1", "x", "dev/unimute/patch/donor/X",
                        List.of(member, member), ForgeVanillaPatchTable.Kind.INTERFACE_DEFAULT,
                        "net/minecraftforge/common/extensions/IForgeItem", "证据", "证据"));
        assertTrue(duplicate.getMessage().contains("ClassFormatError"), duplicate.getMessage());
    }

    @Test
    void missingDonorIsRefusedRatherThanSilentlySkipped() throws IOException {
        byte[] vanilla;
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            try (InputStream stream = jar.getInputStream(jar.getEntry("net/minecraft/class_29.class"))) {
                vanilla = stream.readAllBytes();
            }
        }
        ClassPatchAppender.Result refused = ForgeVanillaPatchTable.applyTo(
                "net/minecraft/class_29", vanilla, donor -> null);
        assertFalse(refused.applied(), "来源类没装配时不许当成「不用补」");
        assertTrue(refused.detail().contains("PlayerDataStoragePatchDonor"), refused.detail());

        ClassPatchAppender.Result untouched =
                ForgeVanillaPatchTable.applyTo("net/minecraft/class_999999", vanilla, donor -> null);
        assertTrue(untouched.skipped(), "表里没有这个类时原样返回，且是一次显式跳过而不是成功");
    }

    /**
     * lambda 别名行的专属判据：落的是「第二个名字、同一份体」。
     *
     * <p>别名行（{@code lambda$setViewDistance$0} / {@code lambda$tick$8}）与普通补丁行不同——它补的不是
     * Forge 加的成员，而是原版某个孪生方法在 ForgeGradle 重编译源码里的另一个名字。判据因此有两条：
     * <b>别名本身原版没有</b>（有就是重复成员，与 {@link #everyMemberIsAbsentFromTheRealVanillaBytes} 同判），
     * <b>同描述符的孪生方法必须在原版字节里存在且访问标志与 donor 声明一致</b>——孪生不在场说明这行的
     * 数据写错了（体从它抄、名字与它同形），抄一个不存在的孪生等于编造。
     */
    @Test
    void lambdaAliasRowsHaveAVanillaTwinWithTheSameDescriptorAndFlags() throws IOException {
        record AliasRow(String target, String alias, String aliasDescriptor, String twin, int twinAccess) {}
        List<AliasRow> rows = List.of(
                new AliasRow(ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                        ForgeVanillaPatchTable.VIEW_DISTANCE_LAMBDA_ALIAS,
                        ForgeVanillaPatchTable.VIEW_DISTANCE_LAMBDA_ALIAS_DESCRIPTOR,
                        "method_17219", 4098),
                new AliasRow(ForgeVanillaPatchTable.PARTICLE_ENGINE_INTERNAL,
                        ForgeVanillaPatchTable.TICK_LAMBDA_ALIAS,
                        ForgeVanillaPatchTable.TICK_LAMBDA_ALIAS_DESCRIPTOR,
                        "method_18125", 4106));
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            for (AliasRow row : rows) {
                ForgeVanillaPatchTable.Entry tableRow = ForgeVanillaPatchTable.entries().stream()
                        .filter(entry -> entry.targetClass().equals(row.target())
                                && entry.members().stream().anyMatch(member -> member.name().equals(row.alias())))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError(row.target() + "#" + row.alias()
                                + " 这一行从表里消失了：本条记录与表脱钩了"));
                ClassNode target = readEntry(jar, tableRow, new ArrayList<>());
                boolean aliasPresent = declares(target, new ClassPatchAppender.Member(row.alias(),
                        row.aliasDescriptor()));
                assertFalse(aliasPresent, row.target() + " 原版里已经有别名 " + row.alias()
                        + "：别名行落下去就是重复成员，JVM 会以 ClassFormatError 拒绝整份字节");
                MethodNode twin = target.methods.stream()
                        .filter(method -> method.name.equals(row.twin()))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError(row.target() + " 里没有孪生方法 " + row.twin()
                                + "：别名行的体与访问标志都是从它抄的，孪生不在场说明这行数据写错了"));
                assertEquals(row.aliasDescriptor(), twin.desc,
                        row.target() + "#" + row.twin() + " 与别名行的描述符不一致：别名行抄的就是它的体");
                assertEquals(row.twinAccess(), twin.access,
                        row.target() + "#" + row.twin() + " 的访问标志与 donor 要声明的那份不一致："
                                + "别名成员必须与孪生同形，mixin 注入器才按 Forge 运行时的形态对待它");
            }
        }
    }

    private static ClassNode readEntry(ZipFile jar, ForgeVanillaPatchTable.Entry entry, List<String> problems)
            throws IOException {
        ZipEntry classFile = jar.getEntry(entry.targetClass() + ".class");
        if (classFile == null) {
            problems.add("原版 jar 里没有 " + entry.targetClass()
                    + "（" + entry.officialName() + "）：这一行的宿主内部名写错了，"
                    + "按它取字节只会取到空或者别的类");
            return null;
        }
        ClassNode node = new ClassNode();
        try (InputStream stream = jar.getInputStream(classFile)) {
            new ClassReader(stream.readAllBytes()).accept(node, 0);
        }
        return node;
    }

    private static boolean declares(ClassNode node, ClassPatchAppender.Member member) {
        if (member.isMethod()) {
            for (MethodNode method : node.methods) {
                if (method.name.equals(member.name()) && method.desc.equals(member.descriptor())) {
                    return true;
                }
            }
            return false;
        }
        for (FieldNode field : node.fields) {
            if (field.name.equals(member.name()) && field.desc.equals(member.descriptor())) {
                return true;
            }
        }
        return false;
    }
}
