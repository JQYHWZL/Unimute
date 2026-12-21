package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.AttributionTable;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「查不到来源」不许写成「三处都没有」——这条闸门钉住三次真实的误杀形态。
 *
 * <h2>它是为哪一次误杀写的</h2>
 *
 * <p>真实制品 `touhou_little_maid` 的 {@code @Accessor("openSound")}：Forge 的补丁**确实**给
 * {@code FenceGateBlock} 加了 {@code openSound}/{@code closeSound} 两个字段，我们那张补丁面表里也有一行
 * {@code MEMBER_UNRESOLVED ... reason=name-not-in-srg（所以这一档只能是补丁自己加的名字）}。
 * 但 {@link PatchProvenance#factOf} 当时只查「精确命中的来源」与「这个类被覆盖过吗」，
 * 中间那一档（补丁面见过、说不出它从哪来）被折成了 {@link PatchProvenance.Fact.Absent}，
 * 下游据此落 {@code MOD_DEFECT/CLS-005}：**把模组判成写错了成员，而模组是对的。**
 *
 * <h2>三条判据（唯一变量是「有没有正面证据」）</h2>
 *
 * <ol>
 *   <li>补丁面见过这个坐标、但标不出来源 ⇒ {@code Unknown}（我方），**不是** {@code Absent}；</li>
 *   <li>三个来源都完整覆盖了那个类、谁都没有这个坐标 ⇒ 仍然是 {@code Absent}（这才叫正面证据），
 *       归因表按 {@code CLS-005} 给 {@code MOD_DEFECT}；</li>
 *   <li>只拿**未打补丁的原版字节**当证据（表面表里根本没有那个类）⇒ 不许出结论（{@code Unknown}）；
 *       拿错证据的判据必须拒绝作答，而不是给出一个 {@code Absent}。</li>
 * </ol>
 */
class PatchProvenanceUnlabeledTest {

    private static final String HOST_CLASS = "net/minecraft/class_1367";

    /** ① 补丁面见过、标不出来源 ⇒ Unknown（不是 Absent）。 */
    @Test
    void patchSurfaceMemberWithoutSourceIsUnknownNotAbsent(@TempDir Path dir) throws IOException {
        PatchProvenance provenance = PatchProvenance.fromDirectory(bundle(dir, surfaceWithUnlabeledRow()));

        Object fact = provenance.factOf(HOST_CLASS, "openSound");
        PatchProvenance.Fact.Unknown unknown = assertInstanceOf(PatchProvenance.Fact.Unknown.class, fact,
                "补丁面见过这个坐标、说不出它从哪来——归因必须落我方（Unknown），实际: " + fact);
        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(), unknown.code());
        assertTrue(unknown.detail().contains("openSound"), unknown.detail());

        assertFalse(fact instanceof PatchProvenance.Fact.Absent,
                "Absent 是一句关于世界的断言，只有正面证据成立时才许说");
        assertTrue(provenance.unlabeledEvidence(HOST_CLASS, "openSound").isPresent(),
                "宿主形状判定要能拿到「补丁面见过它」这条证据");
    }

    /** ② 三个来源都没有它 ⇒ Absent（正面证据），归因表照旧给 MOD_DEFECT。唯一变量：没有那一行 unlabeled。 */
    @Test
    void memberAbsentFromEverySourceStaysAbsent(@TempDir Path dir) throws IOException {
        PatchProvenance provenance = PatchProvenance.fromDirectory(bundle(dir, surfaceWithOnlyDeclaredRows()));

        Object fact = provenance.factOf(HOST_CLASS, "openSound");
        assertInstanceOf(PatchProvenance.Fact.Absent.class, fact,
                "类被完整覆盖、三个来源都没有它 ⇒ 这是事实（Absent），实际: " + fact);
        assertTrue(provenance.unlabeledEvidence(HOST_CLASS, "openSound").isEmpty(),
                "没有那一行时不得凭空造出「补丁面见过它」");
        assertEquals(AttributionTable.Debt.MOD_DEFECT,
                AttributionTable.of(CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_UNRESOLVED.code(), true),
                "覆盖完整 + 三来源都声明没有 ⇒ 归因表给模组缺陷；这条不变，变的是「什么时候才允许走到这里」");

    }

    /** ③ 拿未打补丁的原版字节当证据 ⇒ 拒绝出结论（Unknown），不许给出 Absent。 */
    @Test
    void unpatchedBytesAloneCannotProveAbsence(@TempDir Path dir) throws IOException {
        PatchProvenance provenance = PatchProvenance.fromDirectory(bundle(dir, surfaceWithoutThatClass()));

        Object fact = provenance.factOf(HOST_CLASS, "openSound");
        PatchProvenance.Fact.Unknown unknown = assertInstanceOf(PatchProvenance.Fact.Unknown.class, fact,
                "只读过未打补丁的原版字节时，「这个成员不存在」不是一个能下的结论，实际: " + fact);
        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(), unknown.code());
    }

    // ---- 夹具：一份真的打包产物（读端与写端同一套） ----

    private static Path bundle(Path dir, String surfaceBody) throws IOException {
        Path vanilla = hostJar(dir.resolve("vanilla.jar"));
        Path surface = surfaceTable(dir.resolve("surface"), surfaceBody);
        Path shim = shimClasses(dir.resolve("shim-classes"));
        Path out = dir.resolve("bundle");
        PreflightTableBundleMain.buildBundle(
                new PreflightTableBundleMain.Options(
                        vanilla, surface, Optional.of(shim), Optional.empty(), "1.20.1", "47.4.28"),
                out);
        return out;
    }

    /** 补丁面那一行：{@code MEMBER_UNRESOLVED}（见过它，说不出它从哪来）。 */
    private static String surfaceWithUnlabeledRow() {
        return String.join("\n",
                "# forge patch surface: vanilla vs patched",
                "MEMBER_UNRESOLVED\t" + HOST_CLASS + "\topenSound\tLnet/minecraft/class_3414;\t"
                        + "name-not-in-srg（SRG 只登记原版成员，所以这一档只能是补丁自己加的名字）\t0\t8",
                "");
    }

    /** 对照：同一个类，只有一条普通声明行（没有那条 unlabeled）。 */
    private static String surfaceWithOnlyDeclaredRows() {
        return String.join("\n",
                "# forge patch surface: vanilla vs patched",
                "MEMBER_ADDED\t" + HOST_CLASS + "\tsomeOtherField\tF\tadded-by-patch\t0\t9",
                "");
    }

    /** 证据源错位：表面表里根本没有这个类（等价于「只读过未打补丁的原版字节」）。 */
    private static String surfaceWithoutThatClass() {
        return String.join("\n",
                "# forge patch surface: vanilla vs patched",
                "MEMBER_ACCESS_CHANGED\tcom/example/Other\ttick\t(I)V\tother class\t1\t1",
                "");
    }

    private static Path hostJar(Path jar) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HOST_CLASS, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "(I)V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 2);
        method.visitEnd();
        writer.visitEnd();
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(HOST_CLASS + ".class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }

    private static Path shimClasses(Path root) throws IOException {
        String shim = "net/minecraftforge/example/UnlabeledShim";
        Path target = root.resolve(shim + ".class");
        Files.createDirectories(target.getParent());
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, shim, null, "java/lang/Object", null);
        writer.visitEnd();
        Files.write(target, writer.toByteArray());
        return root;
    }

    private static Path surfaceTable(Path base, String body) throws IOException {
        int rows = (int) body.lines().filter(line -> !line.startsWith("#") && !line.isBlank()).count();
        Path table = base.resolve("forge-47.4.28-surface-42b42b9a.tsv");
        Files.createDirectories(base);
        Files.writeString(table, body, StandardCharsets.UTF_8);
        String sha = CacheKey.sha256Hex(body.getBytes(StandardCharsets.UTF_8));
        Files.writeString(base.resolve("forge-47.4.28-surface-42b42b9a.properties"), String.join("\n",
                "format=tsv",
                "columns=" + String.join(",", PatchSurfaceTable.COLUMNS),
                "namespace=intermediary",
                "surface=" + table.getFileName(),
                "surface.sha256=" + sha,
                "surface.rows=" + rows,
                "source.vanilla.sha256=34d604be01282a22e502bd41e3ff2cc69eb16f809bf8f59622e6eecd2cf57c70",
                ""), StandardCharsets.UTF_8);
        return table;
    }
}
