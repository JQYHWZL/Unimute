package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 三来源差集的判据：**同一成员在三种来源下分别得到正确标注**，以及**来源标不出来时必须带码拒绝/留痕，
 * 不许默认成原版**。
 *
 * <p>两个方向各有用例：只有「标对了」那一条，判据可能在所有输入上都返回同一个来源还是绿的；
 * 只有「标不出来」那一条，又看不出这张表到底能不能答「来自哪儿」。
 *
 * <p>本类不依赖真实语料（合成快照足够），真实语料那一条在
 * {@link #theRealSurfaceTableAndTheVanillaJarAgreeOnEveryAddedRow()} 里，口径是入库的两份产物。
 */
class ThreeSourceDiffTest {

    private static final String CLASS = "net/minecraft/class_1";
    private static final String SHIM_CLASS = "net/minecraftforge/client/ForgeHooksClient";
    private static final String MEMBER = "tick(I)V";

    /**
     * 同一个成员（同一个类、同一个名字与描述符）分别处在三种来源下，必须得到三个不同的标注。
     *
     * <p>唯一变量是「谁声明了它」：原版快照 / 补丁面的 {@code MEMBER_ADDED} / 垫片快照。
     */
    @Test
    void theSameMemberIsLabeledVanillaPatchOrShimByWhoDeclaresIt() {
        ThreeSourceDiff asVanilla = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of(MEMBER))),
                snapshot("shim", Map.of()),
                surface());
        ThreeSourceDiff asPatch = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of())),
                snapshot("shim", Map.of()),
                surface(row(PatchSurfaceTable.Kind.MEMBER_ADDED, CLASS, "tick", "(I)V")));
        ThreeSourceDiff asShim = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of())),
                snapshot("shim", Map.of(SHIM_CLASS, Set.of(MEMBER))),
                surface());

        assertEquals(Set.of(MemberSource.VANILLA), asVanilla.requireSources(CLASS, MEMBER),
                "原版快照声明的成员必须标成「原版」");
        assertEquals(Set.of(MemberSource.PATCH_ADDED), asPatch.requireSources(CLASS, MEMBER),
                "补丁面 MEMBER_ADDED 且原版没有它，必须标成「补丁加」");
        assertEquals(Set.of(MemberSource.SHIM_ADDED), asShim.requireSources(SHIM_CLASS, MEMBER),
                "只有垫片快照声明的成员必须标成「垫片加」");

        assertNotEquals(asVanilla.requireSources(CLASS, MEMBER), asPatch.requireSources(CLASS, MEMBER),
                "三种来源必须给出三个不同的标注，否则这一列是常量");
        assertNotEquals(asPatch.requireSources(CLASS, MEMBER), asShim.requireSources(SHIM_CLASS, MEMBER),
                "补丁加与垫片加不许折成同一个值");
    }

    /** 访问位变化（{@code MEMBER_ACCESS_CHANGED}）描述的是**原版已有**的成员，必须标成原版而不是补丁加。 */
    @Test
    void aMemberWhoseAccessThePatchChangedIsStillLabeledVanilla() {
        ThreeSourceDiff diff = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of(MEMBER))),
                snapshot("shim", Map.of()),
                surface(row(PatchSurfaceTable.Kind.MEMBER_ACCESS_CHANGED, CLASS, "tick", "(I)V")));

        assertEquals(Set.of(MemberSource.VANILLA), diff.requireSources(CLASS, MEMBER),
                "补丁只改了访问位：这个成员原版自己声明着，读成「补丁加」就是那 179 条 GlStateManager 字段的误读");
    }

    /**
     * 来源标不出来：补丁面自己记着 {@code MEMBER_UNRESOLVED}，我们**没有资格**把它读成任何一种来源。
     *
     * <p>三个断言缺一不可：三结局是 {@code Unlabeled}、要求来源时带码拒、导出之后那一行仍带着码。
     */
    @Test
    void aRowWhoseSourceCannotBeDeterminedIsRefusedWithACodeInsteadOfBeingCalledVanilla(@TempDir Path dir)
            throws IOException {
        ThreeSourceDiff diff = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of(MEMBER))),
                snapshot("shim", Map.of()),
                surface(row(PatchSurfaceTable.Kind.MEMBER_UNRESOLVED, CLASS, "valueOf",
                        "(Ljava/lang/String;)Lnet/minecraft/class_1;")));

        String coordinate = "valueOf(Ljava/lang/String;)Lnet/minecraft/class_1;";
        Object attribution = diff.attributionOf(CLASS, coordinate);
        ThreeSourceDiff.Attribution.Unlabeled unlabeled =
                assertInstanceOf(ThreeSourceDiff.Attribution.Unlabeled.class, attribution,
                        "补丁面说「这一行没有资格下结论」，我们就必须答「标不出来」，不许折成任何一种来源");
        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(), unlabeled.code());

        ThreeSourceDiff.UnlabeledSourceException refused = assertThrows(
                ThreeSourceDiff.UnlabeledSourceException.class,
                () -> diff.requireSources(CLASS, coordinate),
                "要求来源时必须抛，不许回一个空集合或一个默认值");
        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(), refused.code());

        Path table = diff.write(dir, "ThreeSourceDiffTest");
        ThreeSourceDiff readBack = ThreeSourceDiff.read(table);
        assertEquals(1, readBack.unlabeled().size(), "没有结论的行必须留在表里，不许在导出时被丢掉");
        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(),
                readBack.unlabeled().get(0).code(), "导出/读回之后那一行的码必须还在");
        assertEquals(1, readBack.rows(MemberSource.VANILLA).size(),
                "原版的 tick 行仍在表里：没有结论的行不许把别的行挤掉");
    }

    /** 补丁面说「加了成员」，而我们手上的原版字节里它就在：整张表带码拒，不许照抄旧表的结论。 */
    @Test
    void aSurfaceClaimThatContradictsTheVanillaBytesIsRefusedWithThePatchProvenanceCode() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of(MEMBER))),
                snapshot("shim", Map.of()),
                surface(row(PatchSurfaceTable.Kind.MEMBER_ADDED, CLASS, "tick", "(I)V"))));
        assertTrue(refused.getMessage().startsWith(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "矛盾必须带 PATCH_PROVENANCE_MISMATCH 出去，实际: " + refused.getMessage());
        assertTrue(refused.getMessage().contains(CLASS + "#" + MEMBER),
                "拒绝理由必须点名是哪一行，实际: " + refused.getMessage());
    }

    /** 消费方按来源过滤：只要某个来源的行，不多不少，「标不出来」的行不混进来。 */
    @Test
    void filteringBySourceReturnsExactlyTheRowsThatSourceLabels() {
        ThreeSourceDiff diff = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of(MEMBER, "hurt(F)V"))),
                snapshot("shim", Map.of(SHIM_CLASS, Set.of("getFrameTime()F"))),
                surface(
                        row(PatchSurfaceTable.Kind.MEMBER_ADDED, CLASS, "lastBrightnessX", "F"),
                        row(PatchSurfaceTable.Kind.MEMBER_UNRESOLVED, CLASS, "valueOf", "(Ljava/lang/String;)V")));

        assertEquals(2, diff.rows(MemberSource.VANILLA).size());
        assertEquals(1, diff.rows(MemberSource.PATCH_ADDED).size());
        assertEquals(1, diff.rows(MemberSource.SHIM_ADDED).size());
        for (ThreeSourceDiff.Row row : diff.rows(MemberSource.PATCH_ADDED)) {
            assertEquals(MemberSource.PATCH_ADDED, row.source());
            assertEquals(CLASS, row.className());
            assertEquals("lastBrightnessX:F", row.memberText());
        }
        assertEquals(1, diff.unlabeled().size(), "标不出来的行单独一栏，不进任何一种来源的过滤结果");
        assertTrue(diff.summary().contains("source.patch=1"), "摘要里必须印出每个来源的行数: " + diff.summary());
        assertTrue(diff.summary().contains("unlabeled=1"), "摘要里必须印出没有结论的行数: " + diff.summary());
        assertTrue(diff.summary().contains("threshold=none"), "事实表没有门槛也要写明: " + diff.summary());
    }

    /** 读过的那份表正文被改过：带码拒，不许拿一份与清单不符的表去答「来自哪儿」。 */
    @Test
    void aTableReadBackWithATamperedBodyIsRefused(@TempDir Path dir) throws IOException {
        ThreeSourceDiff diff = ThreeSourceDiff.build(
                snapshot("vanilla", Map.of(CLASS, Set.of(MEMBER))),
                snapshot("shim", Map.of()),
                surface());
        Path table = diff.write(dir, "ThreeSourceDiffTest");
        Files.writeString(table, "# 手工追加的一行\n", StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.APPEND);

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> ThreeSourceDiff.read(table));
        assertTrue(refused.getMessage().startsWith(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()),
                "正文与清单不符必须带 HOST_INDEX_PROVENANCE_MISMATCH 出去，实际: " + refused.getMessage());
    }

    /** 来源列读不懂（或两列互相矛盾）：带码拒，不许按「不认识就当原版」放行。 */
    @Test
    void anUnreadableSourceColumnIsRefusedInsteadOfDefaultingToVanilla(@TempDir Path dir) throws IOException {
        Path table = dir.resolve("three-source-handwritten.tsv");
        String body = String.join("\n",
                "# hand-written",
                String.join("\t", ThreeSourceDiff.COLUMNS),
                CLASS + "\t" + MEMBER + "\t(I)V\t原版\tне-vanilla\tdeclared-by-vanilla-client-jar\t",
                "") ;
        Files.writeString(table, body, StandardCharsets.UTF_8);
        writeSidecar(table, body);

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> ThreeSourceDiff.read(table));
        assertTrue(refused.getMessage().startsWith(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()),
                "来源列读不懂必须带码拒，实际: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("不许默认成原版"), "拒绝理由要写清为什么不放行，实际: "
                + refused.getMessage());
    }

    /**
     * 真实语料：入库的旧表 + 入库的原版 jar 必须互相讲得通。
     *
     * <p>判据是三条**无条件**的数，全部来自两份入库产物：{@code MEMBER_ADDED=95} 行全部标成「补丁加」、
     * {@code MEMBER_UNRESOLVED=7003} 行全部落「没有结论」、原版行数等于原版 jar 的成员数（加 21 条类级访问位变化）。
     * 这条用例同时证明「旧表的结论在我们的字节上复核得过」——有矛盾的话 {@code build} 会直接拒。
     */
    @Test
    void theRealSurfaceTableAndTheVanillaJarAgreeOnEveryAddedRow() throws IOException {
        Path repository = ClauseRegistry.resolveRepositoryRoot();
        Path vanillaJar = repository.resolve("libs/minecraft-1.20.1-intermediary.jar");
        Path surfaceTable = repository.resolve("libs/forge-47.4.28-surface-42b42b9a.tsv");
        assertTrue(Files.isRegularFile(vanillaJar), "入库的原版 jar 不在: " + vanillaJar);

        MemberSnapshot vanilla = MemberSnapshot.of("vanilla-client-jar", HostClassIndex.ofJar(vanillaJar));
        PatchSurfaceTable.Table surface = PatchSurfaceTable.read(surfaceTable);
        ThreeSourceDiff diff = ThreeSourceDiff.build(vanilla, new MemberSnapshot("our-shim-face(absent)", Map.of()),
                surface);

        assertEquals(95, diff.rows(MemberSource.PATCH_ADDED).size(),
                "旧表记着 surface.members.added=95，标成补丁加的必须正好 95 行");
        assertEquals(7003, diff.unlabeled().size(),
                "旧表记着 surface.members.unresolved.name=7003，没有结论的必须正好 7003 行");
        assertEquals(0, diff.rows(MemberSource.SHIM_ADDED).size(), "这次没给垫片源：那一栏必须是 0，不是缺席");
        assertEquals(vanilla.memberCount() + 21, diff.rows(MemberSource.VANILLA).size(),
                "原版行 = 原版 jar 的成员数 + 21 条类级 CLASS_ACCESS_CHANGED");
        for (ThreeSourceDiff.Row row : diff.rows(MemberSource.PATCH_ADDED)) {
            assertFalse(vanilla.declares(row.className(), row.memberText()),
                    "标成补丁加的行在原版字节里必须不存在: " + row.className() + "#" + row.memberText());
        }
    }

    private static MemberSnapshot snapshot(String label, Map<String, Set<String>> declarations) {
        return new MemberSnapshot(label, new TreeMap<>(declarations));
    }

    private static PatchSurfaceTable.Table surface(PatchSurfaceTable.Row... rows) {
        return new PatchSurfaceTable.Table(
                Path.of("synthetic-surface.tsv"), "0".repeat(64), List.of(rows), Map.of());
    }

    private static PatchSurfaceTable.Row row(
            PatchSurfaceTable.Kind kind, String className, String member, String descriptor) {
        return new PatchSurfaceTable.Row(kind, className, member, descriptor, "synthetic");
    }

    private static void writeSidecar(Path table, String body) throws IOException {
        String sha = dev.unimute.cache.CacheKey.sha256Hex(body.getBytes(StandardCharsets.UTF_8));
        String name = table.getFileName().toString();
        Path sidecar = table.getParent().resolve(name.substring(0, name.length() - ".tsv".length()) + ".properties");
        Files.writeString(sidecar, String.join("\n",
                "format=" + ThreeSourceDiff.FORMAT,
                "columns=" + String.join(",", ThreeSourceDiff.COLUMNS),
                "table=" + name,
                "table.sha256=" + sha,
                ""), StandardCharsets.UTF_8);
    }
}
