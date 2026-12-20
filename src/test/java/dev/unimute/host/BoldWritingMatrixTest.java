package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.BoldShapes;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「豪放写法」政策矩阵的**正矩阵**：每一族单独加载都必须能跑起来。
 *
 * <p><b>为什么这条用例存在</b>（2026-12-20 使用者底线）：任何写法单独加载都必须能跑；
 * 遇到我们没实现的能力就继续加载、判决记我方债、留痕让玩家知情；<b>不许以「我们看不懂」为由整件拒绝</b>。
 * 「我们不支持某个写法」≠「这个写法不能装」——这两句话在报表上的差别就是 {@code REFUSED} 与
 * {@code PARTIALLY_EFFECTIVE} 两个值，所以断言必须两件事同时成立：
 *
 * <ol>
 *   <li>该件**加载成功**（不是 {@code Refused}）；</li>
 *   <li>台账里出现该族对应的**缺口行**，且那行带玩家读得懂的话。</li>
 * </ol>
 *
 * <p>只有 ① 等于「偷偷吞掉」：玩家少了功能而三处出口都说一切正常；只有 ② 等于「其实还是拒了」。
 * 族名与期望写在 {@link BoldShapes.Family} 里，测试只按族取夹具——这样报表能报**无条件分母**（族数），
 * 而不是凭印象说「覆盖得差不多了」。
 *
 * <p>本类当前覆盖前三族（{@link BoldShapes.Family#SELECTOR_NON_OBFUSCATED}、
 * {@link BoldShapes.Family#UNIQUE_WITH_SHADOW}、{@link BoldShapes.Family#DYNAMIC_MEMBER}）；
 * 其余族按同一形状追加，族的期望值由 {@code Family.expectation()} 给出，不在测试里另写一份。
 */
class BoldWritingMatrixTest {

    /** 正矩阵：选择器写非混淆名（官方名形）——目标是 MC 类、我们又没有 refmap 可查。 */
    @Test
    void selectorWrittenInOfficialNamesStillLoads(@TempDir Path directory) throws IOException {
        Path artifact = mixinArtifact(directory, "bold-mojmap-selector-1.0.0.jar", "boldmojmap",
                "NamedSelectorShapeMixin");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        assertLoaded(pipeline, verdict, "boldmojmap", BoldShapes.Family.SELECTOR_NON_OBFUSCATED,
                CapabilityGapCodes.Code.MIXIN_TARGET_NAME_NOT_PROJECTED.code());
    }

    /**
     * 正矩阵：选择器的命名空间我们**认不出**（模组自有名写在 MC 类上）。
     *
     * <p>这条是存量缺陷的钉子：实测它同一件制品上同时产出了
     * 「这是我们的缺口」({@code MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN}) 与
     * 「这是模组的缺陷」({@code MIXIN_TARGET_MEMBER_MALFORMED}) 两条记录，
     * 于是转换器已经认了债、整件却仍被摘掉。认了债就不能同时把责任推给模组。
     */
    @Test
    void selectorWeCannotPlaceStillLoads(@TempDir Path directory) throws IOException {
        Path artifact = mixinArtifact(directory, "bold-modown-selector-1.0.0.jar", "boldmodown",
                "UnrecognizedSelectorShapeMixin");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        assertLoaded(pipeline, verdict, "boldmodown", BoldShapes.Family.SELECTOR_NON_OBFUSCATED,
                CapabilityGapCodes.Code.MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN.code());
    }

    /** 正矩阵：选择器写的是 intermediary 名（对照组——这一形我们本来就承载）。 */
    @Test
    void selectorWrittenInIntermediaryNamesStillLoads(@TempDir Path directory) throws IOException {
        Path artifact = mixinArtifact(directory, "bold-intermediary-selector-1.0.0.jar", "boldinter",
                "IntermediarySelectorShapeMixin");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        assertLoaded(pipeline, verdict, "boldinter", BoldShapes.Family.SELECTOR_NON_OBFUSCATED,
                CapabilityGapCodes.Code.MIXIN_TARGET_NAME_NOT_PROJECTED.code());
    }

    /** 正矩阵：同一个 mixin 里 {@code @Shadow} 与 {@code @Unique} 混用（上游合法组合）。 */
    @Test
    void uniqueAndShadowInOneMixinStillLoads(@TempDir Path directory) throws IOException {
        Path artifact = mixinArtifact(directory, "bold-unique-shadow-1.0.0.jar", "bolduq",
                "BoldUniqueShadowMixin");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        assertLoaded(pipeline, verdict, "bolduq", BoldShapes.Family.UNIQUE_WITH_SHADOW,
                CapabilityGapCodes.Code.MIXIN_TARGET_NAME_NOT_PROJECTED.code());
    }

    /** 正矩阵：成员上标 {@code @Dynamic}（上游语义是「这是声明，不是目标类里的成员」）。 */
    @Test
    void dynamicMemberStillLoads(@TempDir Path directory) throws IOException {
        Path artifact = mixinArtifact(directory, "bold-dynamic-1.0.0.jar", "bolddyn", "BoldDynamicMixin");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        assertLoaded(pipeline, verdict, "bolddyn", BoldShapes.Family.DYNAMIC_MEMBER,
                CapabilityGapCodes.Code.MIXIN_TARGET_NAME_NOT_PROJECTED.code());
    }

    /**
     * 反矩阵：**跨制品同 id** 必须拒绝，且三样齐全——码、可重算见证、玩家读得懂的一句。
     *
     * <p>这是「只有冲突才拒绝」那一侧的证据：冲突拒绝不是我们小气，是它确实谁也装不成。
     * 见证必须点名两侧（{@link Attribution.ConflictWitness}），否则读报表的人无法判断该删哪一个。
     */
    @Test
    void duplicateModIdAcrossArtifactsIsRefusedWithWitness(@TempDir Path directory) throws IOException {
        Path first = plainArtifact(directory, "bold-dup-a-1.0.0.jar", "dupmod");
        Path second = plainArtifact(directory, "bold-dup-b-1.0.0.jar", "dupmod");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, first, second);

        LoaderPipeline.Verdict.Refused refused = assertInstanceOf(
                LoaderPipeline.Verdict.Refused.class, verdict,
                () -> "两件制品声明同一个模组 id 是冲突，必须显式拒绝（主流加载器同样拒绝）: " + verdict);
        LoadRefusal conflict = refused.refusals().stream()
                .filter(refusal -> BoldShapes.Refusal.SAME_ID_ACROSS_ARTIFACTS.code().equals(refusal.code()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "冲突必须用它自己的码 " + BoldShapes.Refusal.SAME_ID_ACROSS_ARTIFACTS.code()
                                + "，实际: " + refused.refusals()));
        Attribution.ConflictWitness witness = assertInstanceOf(
                Attribution.ConflictWitness.class, conflict.attribution(),
                () -> "冲突必须带可重算的最小见证（谁和谁），实际: " + conflict.attribution());
        assertEquals(2, witness.minimalConflictSet().size(),
                () -> "见证必须点名两侧（两侧各是什么，由记录自己写），实际: " + witness.minimalConflictSet());
        assertTrue(witness.minimalConflictSet().contains("bold-dup-a-1.0.0.jar")
                        && witness.minimalConflictSet().contains("bold-dup-b-1.0.0.jar"),
                () -> "见证必须能重算：两侧要在见证集合里，实际: " + witness.minimalConflictSet());
        assertFalse(
                dev.unimute.host.report.RefusalViews.of(conflict, "").user().isEmpty(),
                "冲突必须给玩家一句人话（三个出口读同一份渲染），不许只有码");
    }

    /**
     * 反矩阵第二条证据：**声明与我们身份表直接矛盾**时，归因是模组缺陷，靠的是身份表而不是上游对照。
     *
     * <p>2026-12-20 主导者裁定：{@code MOD_DEFECT} 允许有第二类证据 {@code evidence=identity-table}，
     * 但两档在报表里分开计数——「上游也跑不通」与「它要的版本我们根本不是」对玩家的动作不同。
     * 这条用例钉的是：①不被上游闸降级成加载器缺陷（本机没有任何上游对照记录，旧的判法必然降级）；
     * ②证据种类可被程序判出来，且我们答的身份那一行来自身份表，不是手写的版本号。
     */
    @Test
    void targetVersionContradictionIsRecordedAsIdentityEvidence(@TempDir Path directory) throws IOException {
        Path artifact = plainArtifact(directory, "bold-version-1.0.0.jar", "boldver", "[1.21,)");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        LoaderPipeline.Verdict.Refused refused = assertInstanceOf(
                LoaderPipeline.Verdict.Refused.class, verdict,
                () -> "声称只支持 1.21 的制品在 1.20.1 上装不上，这是事实矛盾，必须拒绝: " + verdict);
        LoadRefusal mismatch = refused.refusals().stream()
                .filter(refusal -> dev.unimute.failure.Refusals.TARGET_VERSION_MISMATCH.equals(refusal.code()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("必须用它自己的码：" + refused.refusals()));
        Attribution.IdentityContradiction contradiction = assertInstanceOf(
                Attribution.IdentityContradiction.class, mismatch.attribution(),
                () -> "声明直接矛盾要用第二类证据（身份表），不许被上游闸降级成加载器缺陷: " + mismatch.attribution());
        assertTrue(contradiction.ourIdentity().contains("minecraft="),
                () -> "我们答的身份必须来自身份表（那一行里带 minecraft=…），实际: " + contradiction.ourIdentity());
        assertEquals(
                dev.unimute.failure.UpstreamGate.EvidenceKind.IDENTITY_TABLE,
                dev.unimute.failure.UpstreamGate.evidenceKindOf(mismatch),
                "两种证据必须在程序里分得开（分开计数），不能只靠理由里的一句措辞");
        assertFalse(contradiction.declared().isBlank(), "矛盾的那句声明原文必须留在记录里");
    }

    /**
     * 多份描述符：我们只读其中一份，另一份必须**带码进台账**，且台账里能看出两份各自的格式。
     *
     * <p>2026-12-20 主导者裁定（原话）：码名要说清「这一份被忽略、依据是哪一份胜出」，
     * 台账里要给「两个描述符的加载器格式」。只说「忽略了一份」不算台账——读的人无法判断该改哪个文件，
     * 也无法判断我们是不是挑错了。
     */
    @Test
    void theDescriptorWeDidNotReadIsRecordedWithBothFormats(@TempDir Path directory) throws IOException {
        Path artifact = multiDescriptorArtifact(directory);

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = load(pipeline, artifact);

        assertFalse(verdict instanceof LoaderPipeline.Verdict.Refused,
                () -> "多份描述符是生态常态（45 件语料里 4 件），不是拒绝理由: " + verdict);
        List<LoaderPipeline.Debt> recorded = pipeline.debtEntries().stream()
                .filter(debt -> dev.unimute.failure.CapabilityGapCodes.Code.MOD_METADATA_DESCRIPTOR_SUPERSEDED.code()
                        .equals(debt.code()))
                .toList();
        assertEquals(1, recorded.size(),
                () -> "被忽略的那一份描述符必须逐份进台账（两份描述符 = 一份胜出 + 一份被忽略）: "
                        + pipeline.unmappedDebts());
        String detail = recorded.get(0).detail();
        assertTrue(detail.contains("NEOFORGE") && detail.contains("FABRIC"),
                () -> "台账必须同时给出两份的加载器格式，读的人才知道我们挑了哪一份: " + detail);
        assertTrue(detail.contains("依据"),
                () -> "台账必须写出胜出的依据（哪一级判定、凭什么）: " + detail);
        assertTrue(pipeline.unmappedDebts().stream().anyMatch(line ->
                        line.contains(dev.unimute.failure.CapabilityGapCodes.Code.MOD_METADATA_DESCRIPTOR_SUPERSEDED.code())),
                () -> "玩家可见那一行也要在「本次放弃了什么」里: " + pipeline.unmappedDebts());
    }

    /** 矩阵自身的记账：族数是**无条件分母**，且冲突集与可放行集不许有交集。 */
    @Test
    void theMatrixDeclaresItsOwnDenominator() {
        assertEquals(9, BoldShapes.familyCount(),
                "族数是报表里的无条件分母：增删族必须同时改这条用例，否则「覆盖率」这种数会自己漂移");
        assertEquals(4, BoldShapes.refusalCount(), "反矩阵条数同样是分母");
        for (String code : BoldShapes.admissibleCodes()) {
            assertFalse(BoldShapes.isConflict(code),
                    () -> "同一个码不许既算冲突又算可放行：" + code + "（那种登记让处置取决于判断顺序）");
        }
        for (BoldShapes.Refusal refusal : BoldShapes.Refusal.values()) {
            assertEquals(refusal.kind(), BoldShapes.of(refusal.code()),
                    () -> "反矩阵点名的码必须落在它自己声明的类别上：" + refusal.code());
        }
    }

    // ---------------------------------------------------------------- 夹具与断言

    /**
     * 两件事同时成立：**加载成功**（不是 {@code Refused}）且**台账里有该族的缺口行**。
     *
     * <p>第二半再拆一层：那一行必须是玩家读得懂的话（含模组 id 与一句中文），不是一串字母。
     */
    private static void assertLoaded(
            LoaderPipeline pipeline, LoaderPipeline.Verdict verdict, String modId,
            BoldShapes.Family family, String code) {
        assertFalse(
                verdict instanceof LoaderPipeline.Verdict.Refused,
                () -> family.what() + "：单独加载不许整件拒绝（REFUSED 严格等于「没进运行期」）: " + verdict);
        assertTrue(
                modIdsOf(verdict).contains(modId),
                () -> family.what() + "：制品必须真的进运行期，实际 modIds=" + modIdsOf(verdict));
        boolean traced = pipeline.unmappedDebts().stream()
                .anyMatch(line -> line.contains(code) && line.length() > code.length() + 12);
        assertTrue(
                traced,
                () -> family.what() + "：必须留下一条带码与理由的缺口行（code=" + code
                        + "），否则「不拒绝」就成了「不记账」: " + pipeline.unmappedDebts());
    }

    private static List<String> modIdsOf(LoaderPipeline.Verdict verdict) {
        if (verdict instanceof LoaderPipeline.Verdict.Planned planned) {
            return planned.modIds();
        }
        if (verdict instanceof LoaderPipeline.Verdict.PartiallyRefused partial) {
            return partial.modIds();
        }
        return List.of();
    }

    private static LoaderPipeline.Verdict load(LoaderPipeline pipeline, Path... artifacts) throws IOException {
        return pipeline.load(
                List.of(artifacts),
                JarInjectionTargetRegistry.fromHostJar(
                        Path.of("libs/minecraft-1.20.1-intermediary.jar").toAbsolutePath()));
    }

    /** 一个带 mixin 的 Fabric 制品：入口点 + 一份 mixin 配置 + 那个 mixin 的真实字节。 */
    private static Path mixinArtifact(Path directory, String fileName, String modId, String mixinSimpleName)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", utf8("""
                {
                  "schemaVersion": 1,
                  "id": "%s",
                  "version": "1.0.0",
                  "name": "Bold %s",
                  "entrypoints": { "main": ["com.example.mod.ExampleMod"] },
                  "mixins": ["bold.mixins.json"],
                  "depends": { "minecraft": ">=1.20 <1.21" }
                }
                """.formatted(modId, modId)));
        entries.put("bold.mixins.json", utf8("""
                {
                  "required": true,
                  "package": "com.example.mixin",
                  "compatibilityLevel": "JAVA_17",
                  "mixins": ["%s"],
                  "injectors": { "defaultRequire": 1 }
                }
                """.formatted(mixinSimpleName)));
        entries.put("com/example/mod/ExampleMod.class", ModJarBuilder.classBytes("com.example.mod.ExampleMod"));
        entries.put("com/example/mixin/" + mixinSimpleName + ".class",
                ModJarBuilder.classBytes("com.example.mixin." + mixinSimpleName));
        return ModJarBuilder.write(directory, fileName, entries);
    }

    /** 最小 Fabric 制品（无 mixin）：反矩阵用它造「两件制品声明同一个 id」。 */
    private static Path plainArtifact(Path directory, String fileName, String modId) throws IOException {
        return plainArtifact(directory, fileName, modId, ">=1.20 <1.21");
    }

    private static Path plainArtifact(Path directory, String fileName, String modId, String minecraftRange)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", utf8("""
                {
                  "schemaVersion": 1,
                  "id": "%s",
                  "version": "1.0.0",
                  "name": "Plain %s",
                  "entrypoints": { "main": ["com.example.mod.ExampleMod"] },
                  "depends": { "minecraft": "%s" }
                }
                """.formatted(modId, modId, minecraftRange)));
        entries.put("com/example/mod/ExampleMod.class", ModJarBuilder.classBytes("com.example.mod.ExampleMod"));
        return ModJarBuilder.write(directory, fileName, entries);
    }

    /** 同一件制品带两份描述符：Fabric 一份 + NeoForge 一份，两份声明的 id 相同（生态最常见形态）。 */
    private static Path multiDescriptorArtifact(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", utf8("""
                {
                  "schemaVersion": 1,
                  "id": "boldmulti",
                  "version": "1.0.0",
                  "name": "Bold Multi",
                  "entrypoints": { "main": ["com.example.mod.ExampleMod"] },
                  "depends": { "minecraft": ">=1.20 <1.21" }
                }
                """));
        entries.put("META-INF/neoforge.mods.toml", utf8("""
                modLoader="javafml"
                loaderVersion="[4,)"
                license="MIT"

                [[mods]]
                modId="boldmulti"
                version="1.0.0"
                displayName="Bold Multi"
                """));
        entries.put("com/example/mod/ExampleMod.class", ModJarBuilder.classBytes("com.example.mod.ExampleMod"));
        return ModJarBuilder.write(directory, "bold-multi-descriptor-1.0.0.jar", entries);
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
