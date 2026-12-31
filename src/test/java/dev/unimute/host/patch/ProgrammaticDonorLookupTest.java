package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 程序化 donor 必须**走既有那条解析路径按名字查到**，而不是「字节里有这段」。
 *
 * <p>这条判据针对的错法很具体：把 ASM 生成的字节写成常量数组塞进补丁调用里，测试只断言
 * 「返回的字节包含 create」——那样一来，表里那一行（{@code donorClass}、成员名、描述符）与真实字节之间
 * 就没有任何东西把它们绑起来，改坏一个成员名也不会红。这里每一步都问真实的那条路：
 * 标签 → {@link ForgePatchMembers#lookupFrom} → 字节 → 追加器 → 目标类字节。
 *
 * <p>夹具：名表与 provenance 读的是仓里那份**真实发布的 donor 产物**（{@code libs/patch-donors/*.jar}），
 * 目标字节读的是 {@code libs/minecraft-1.20.1-intermediary.jar} 里的 {@code class_1886}。
 * 不放行任何合成字节：合成一份 map 会让「名表里到底有没有这一行」这个问题失去意义。
 */
class ProgrammaticDonorLookupTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String TARGET = "net/minecraft/class_1886";
    private static final String CREATE = "create";
    private static final String CREATE_DESCRIPTOR =
            "(Ljava/lang/String;Ljava/util/function/Predicate;)Lnet/minecraft/class_1886;";

    @Test
    void theTableRowNamesTheProgrammaticDonorAndItsMembers() {
        List<ForgeVanillaPatchTable.Entry> rows = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> entry.targetClass().equals(TARGET))
                .toList();
        assertEquals(1, rows.size(), "class_1886 只能有一行：两份补丁追加同一批成员就是 ClassFormatError");

        ForgeVanillaPatchTable.Entry row = rows.get(0);
        assertEquals(ProgrammaticDonors.ENCHANTMENT_CATEGORY, row.donorClass(),
                "表里那一行的 donorClass 必须是程序化标签本身（不许另起一个只有它自己走的标签）");
        assertTrue(row.members().stream().anyMatch(member -> member.name().equals(CREATE)
                        && member.descriptor().equals(CREATE_DESCRIPTOR)),
                "Fail 的是这一条：真机 NoSuchMethodError 点名的就是 "
                        + CREATE + CREATE_DESCRIPTOR + "，表里没有这一行就没有任何东西会把它补上去");
    }

    @Test
    void theLabelResolvesThroughThePublishedNameTablePath() throws IOException {
        Map<String, String> map = publishedNameTable();
        Function<String, byte[]> resource = entry -> {
            throw new AssertionError("程序化标签不该去名表里取条目，实际去取了 " + entry);
        };

        byte[] donor = ForgePatchMembers.lookupFrom(map, resource).apply(ProgrammaticDonors.ENCHANTMENT_CATEGORY);

        ClassNode node = read(donor);
        assertEquals(ProgrammaticDonors.ENCHANTMENT_CATEGORY, node.name,
                "解析出来的必须是这份 donor 自己的字节（按名字查得到，而不是「碰巧有字节」）");
        assertTrue(node.methods.stream().anyMatch(method -> method.name.equals(CREATE)
                        && method.desc.equals(CREATE_DESCRIPTOR)),
                "donor 里没有 create 这一条，后面追加器会在目标类上找不到成员");
    }

    @Test
    void thePublishedNameTableCoversThePatchTableBecauseOfTheProgrammaticEntry() throws IOException {
        Map<String, String> map = publishedNameTable();

        assertEquals(5, map.size(), "发布的这一份名表是五行；程序化那一条**不在**名表里，这正是它要覆盖的缺口");
        assertFalse(map.containsKey(ProgrammaticDonors.ENCHANTMENT_CATEGORY),
                "前置：这份名表里没有程序化标签，否则这条用例证明的是「名表已经覆盖」而不是「程序化覆盖」");
        assertTrue(ForgePatchMembers.coverageProblems(map).isEmpty(),
                "覆盖检查必须把程序化这一档算进来，实际缺: " + ForgePatchMembers.coverageProblems(map));
    }

    @Test
    void patchingTheRealVanillaBytesGrowsTheMemberTheJvmWillSee() throws IOException {
        byte[] vanilla = vanillaBytes();
        assertTrue(read(vanilla).methods.stream().noneMatch(method -> method.name.equals(CREATE)),
                "前置：原版 class_1886 里本来没有 create");

        byte[] donor = ForgePatchMembers.lookupFrom(publishedNameTable(), entry -> {
            throw new AssertionError("程序化标签不该按条目名去取 " + entry);
        }).apply(ProgrammaticDonors.ENCHANTMENT_CATEGORY);

        ClassPatchAppender.Result result =
                ClassPatchAppender.apply(vanilla, donor, ForgeVanillaPatchTable.membersOf(TARGET));
        assertTrue(result.applied(), "补丁没落上: " + result.code() + " " + result.detail());

        ClassNode patched = read(result.bytes());
        MethodNode create = method(patched, CREATE, CREATE_DESCRIPTOR);
        assertTrue((create.access & Opcodes.ACC_STATIC) != 0, "mod 那侧是 invokestatic 打过来的，不是实例方法");
        FieldNode delegate = patched.fields.stream()
                .filter(field -> field.name.equals("delegate")).findFirst().orElseThrow();
        assertEquals("Ljava/util/function/Predicate;", delegate.desc, "delegate 存的就是那个 predicate");

        MethodNode canEnchant = method(patched, "method_8177", "(Lnet/minecraft/class_1792;)Z");
        assertTrue((canEnchant.access & Opcodes.ACC_ABSTRACT) == 0,
                "canEnchant 必须变成具体方法：留着 ACC_ABSTRACT 又带 Code 的字节是非法类，"
                        + "JVM 会在 defineClass 那一步拒绝整份字节，而日志里看不出是谁写坏的");
    }

    @Test
    void theDonorDeclaresExactlyTheMembersTheTableRowAsksFor() throws IOException {
        byte[] donor = ProgrammaticDonors.bytes(ProgrammaticDonors.ENCHANTMENT_CATEGORY)
                .orElseThrow(() -> new AssertionError("程序化 donor 取不到"));
        ClassNode node = read(donor);
        java.util.Set<String> declared = new java.util.HashSet<>();
        node.methods.forEach(method -> declared.add(method.name + method.desc));
        node.fields.forEach(field -> declared.add(field.name + field.desc));

        ForgeVanillaPatchTable.Entry row = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> entry.targetClass().equals(TARGET)).findFirst()
                .orElseThrow(() -> new AssertionError("表里没有 " + TARGET));
        java.util.Set<String> wanted = new java.util.HashSet<>();
        row.members().forEach(member -> wanted.add(member.name() + member.descriptor()));

        assertEquals(wanted, declared,
                "donor 与表必须一一对应：donor 多出成员会被原样搬进原版类（多出来的成员没人消费），"
                        + "少了成员追加器会在定义期拒绝整份字节。实际 donor=" + declared + " 表=" + wanted);
    }

    @Test
    void theSelfEvidenceLineNamesTargetMemberAndSource() {
        PrintStream previous = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            ForgePatchMembers.announceProgrammatic();
        } finally {
            System.setOut(previous);
        }
        String out = captured.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("patch-donor target=class_1886 member=" + CREATE + ":" + CREATE_DESCRIPTOR
                        + " source=programmatic"),
                "自证行必须点名 target/member/source 三样（member 是「名字:描述符」，不是粘连写法）："
                        + "这一档的字节不是从产物里读来的，"
                        + "读日志的人只能靠这一行知道它来自我们，实际: " + out);
    }

    // ---------------------------------------------------------------- lambda 别名两份 donor

    /**
     * lambda 别名两行：走**真实那条解析路径**（标签 → {@link ForgePatchMembers#lookupFrom} → 字节），并且
     * donor 与表一一对应。别名行的数据（成员名/描述符）都在 {@code ForgeVanillaPatchTable} 的常量块里，
     * 这里不重抄一份——抄了就绑不住「改表不改 donor」这类错。
     */
    @Test
    void lambdaAliasDonorsResolveThroughThePublishedPathAndMatchTheirTableRows() throws IOException {
        record AliasRow(String target, String label) {}
        List<AliasRow> rows = List.of(
                new AliasRow(ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                        ProgrammaticDonors.CHUNK_MAP_VIEW_DISTANCE_LAMBDA),
                new AliasRow(ForgeVanillaPatchTable.PARTICLE_ENGINE_INTERNAL,
                        ProgrammaticDonors.PARTICLE_ENGINE_TICK_LAMBDA));
        Map<String, String> map = publishedNameTable();
        assertFalse(map.containsKey(ProgrammaticDonors.CHUNK_MAP_VIEW_DISTANCE_LAMBDA),
                "前置：程序化标签不该出现在发布名表里");
        assertFalse(map.containsKey(ProgrammaticDonors.PARTICLE_ENGINE_TICK_LAMBDA),
                "前置：程序化标签不该出现在发布名表里");

        for (AliasRow row : rows) {
            byte[] donor = ForgePatchMembers.lookupFrom(map, entry -> {
                throw new AssertionError("程序化标签不该去名表里取条目，实际去取了 " + entry);
            }).apply(row.label());

            ClassNode node = read(donor);
            assertEquals(row.label(), node.name,
                    "解析出来的必须是这份 donor 自己的字节（按名字查得到，而不是「碰巧有字节」）");

            ForgeVanillaPatchTable.Entry tableRow = ForgeVanillaPatchTable.entries().stream()
                    .filter(entry -> entry.targetClass().equals(row.target()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("表里没有 " + row.target() + " 这一行"));
            assertEquals(row.label(), tableRow.donorClass(),
                    row.target() + " 这一行的 donorClass 必须就是程序化标签本身");

            java.util.Set<String> declared = new java.util.HashSet<>();
            node.methods.forEach(method -> declared.add(method.name + method.desc));
            java.util.Set<String> wanted = new java.util.HashSet<>();
            tableRow.members().forEach(member -> wanted.add(member.name() + member.descriptor()));
            assertEquals(wanted, declared,
                    row.target() + " 的 donor 与表必须一一对应，实际 donor=" + declared + " 表=" + wanted);
        }
    }

    /**
     * 落到真字节上的两条硬判据：<b>别名成员与孪生方法同访问标志、同指令序列</b>。
     *
     * <p>这条用例就是「真实现，不是假桩」的正面证明：donor 体是从原版孪生方法（{@code method_17219} /
     * {@code method_18125}）逐指令抄的，抄错了任何一条（成员名、参数次序、常量值）都会在这里与孪生方法
     * 的反汇编对不上。加载 {@code _N} 形式的操作码（{@code aload_1} 与 {@code aload 1}）按同一条
     * 「基操作码 + 槽号」归一——那是编码差异，不是语义差异。
     */
    @Test
    void lambdaAliasMembersGrowWithTheTwinAccessFlagsAndAnIdenticalBody() throws IOException {
        record AliasRow(String target, String alias, String aliasDescriptor, String twin) {}
        List<AliasRow> rows = List.of(
                new AliasRow(ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                        ForgeVanillaPatchTable.VIEW_DISTANCE_LAMBDA_ALIAS,
                        ForgeVanillaPatchTable.VIEW_DISTANCE_LAMBDA_ALIAS_DESCRIPTOR, "method_17219"),
                new AliasRow(ForgeVanillaPatchTable.PARTICLE_ENGINE_INTERNAL,
                        ForgeVanillaPatchTable.TICK_LAMBDA_ALIAS,
                        ForgeVanillaPatchTable.TICK_LAMBDA_ALIAS_DESCRIPTOR, "method_18125"));

        Function<String, byte[]> donors = ForgePatchMembers.lookupFrom(publishedNameTable(), entry -> {
            throw new AssertionError("程序化标签不该按条目名去取 " + entry);
        });
        for (AliasRow row : rows) {
            ClassNode vanilla = read(vanillaBytes(row.target()));
            MethodNode twin = vanilla.methods.stream()
                    .filter(method -> method.name.equals(row.twin()) && method.desc.equals(row.aliasDescriptor()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError(row.target() + " 里没有孪生方法 " + row.twin()));

            ClassPatchAppender.Result result = ForgeVanillaPatchTable.applyTo(row.target(),
                    vanillaBytes(row.target()), donors);
            assertTrue(result.applied(), row.target() + " 的别名没落上: " + result.code() + " " + result.detail());

            ClassNode patched = read(result.bytes());
            MethodNode alias = method(patched, row.alias(), row.aliasDescriptor());
            assertEquals(twin.access, alias.access,
                    row.target() + " 的别名成员访问标志必须与孪生方法一致（" + row.twin() + "）");
            assertEquals(normalizedInstructions(twin), normalizedInstructions(alias),
                    row.target() + "#" + row.alias() + " 的指令序列必须与孪生方法 " + row.twin()
                            + " 逐条相同：别名行的体是照抄它的，抄错任何一条都会在这里显形");
        }
    }

    /** {@code _N} 形式的操作码归一成「基操作码 + 槽号」：{@code aload_1} 与 {@code aload 1} 是同一件事。 */
    private static int baseOpcode(int opcode) {
        // ASM 的 Opcodes 接口没有 _N 形常量：按 JVM 指令集数值归一（aload_0..3=42..45、
        // iload_0..3=26..29、istore_0..3=59..62、astore_0..3=75..78）。
        return switch (opcode) {
            case 42, 43, 44, 45 -> Opcodes.ALOAD;
            case 26, 27, 28, 29 -> Opcodes.ILOAD;
            case 59, 60, 61, 62 -> Opcodes.ISTORE;
            case 75, 76, 77, 78 -> Opcodes.ASTORE;
            default -> opcode;
        };
    }

    /** 指令序列的文本形态：操作码（归一后）+ 简单操作数，足以钉住「抄错任何一条」。 */
    private static List<String> normalizedInstructions(MethodNode method) {
        List<String> lines = new ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode insn : method.instructions.toArray()) {
            // 伪指令（LabelNode / LineNumberNode / FrameNode）的 getOpcode() == -1：它们不是字节码指令，
            // 原版孪生方法带行号表/跳转标签，donor 体按指令序列生成不带这些元数据；只比真指令。
            if (insn.getOpcode() < 0) {
                continue;
            }
            StringBuilder line = new StringBuilder().append(baseOpcode(insn.getOpcode()));
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call) {
                line.append(' ').append(call.owner).append('.').append(call.name).append(call.desc);
            } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field) {
                line.append(' ').append(field.owner).append('.').append(field.name).append(' ').append(field.desc);
            } else if (insn instanceof org.objectweb.asm.tree.IntInsnNode push) {
                line.append(' ').append(push.operand);
            } else if (insn instanceof org.objectweb.asm.tree.VarInsnNode local) {
                line.append(' ').append(local.var);
            }
            lines.add(line.toString());
        }
        return lines;
    }

    private static byte[] vanillaBytes(String target) throws IOException {
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            ZipEntry entry = jar.getEntry(target + ".class");
            assertTrue(entry != null, VANILLA_JAR + " 里必须有 " + target);
            return jar.getInputStream(entry).readAllBytes();
        }
    }

    // ---------------------------------------------------------------- 夹具

    /** 发布形态的那份名表：从真实 donor 产物里读，不抄一份进来。 */
    private static Map<String, String> publishedNameTable() throws IOException {
        try (ZipFile jar = new ZipFile(donorJar().toFile())) {
            ZipEntry entry = jar.getEntry(ForgePatchMembers.DONOR_MAP);
            assertTrue(entry != null, "donor 产物里必须有名表 " + ForgePatchMembers.DONOR_MAP);
            return new LinkedHashMap<>(ForgePatchMembers.parseDonorMap(
                    new String(jar.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8)));
        }
    }

    private static Path donorJar() throws IOException {
        try (var files = Files.list(Path.of("libs", "patch-donors"))) {
            return files.filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("libs/patch-donors 下没有 donor 产物"));
        }
    }

    private static byte[] vanillaBytes() throws IOException {
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            ZipEntry entry = jar.getEntry(TARGET + ".class");
            assertTrue(entry != null, VANILLA_JAR + " 里必须有 " + TARGET);
            return jar.getInputStream(entry).readAllBytes();
        }
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static MethodNode method(ClassNode node, String name, String descriptor) {
        Optional<MethodNode> found = node.methods.stream()
                .filter(method -> method.name.equals(name) && method.desc.equals(descriptor))
                .findFirst();
        return found.orElseThrow(() -> new AssertionError(node.name + " 里没有 " + name + descriptor));
    }
}
