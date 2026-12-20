package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.RefusalLine;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 缺依赖报告必须精确到能照着装（设计见 {@code docs/dependency-supply.md} 第一部分）。
 *
 * <p>来由：判决行说得出「needy 要 nowhere，范围 {@code >=1.0}」，说不出玩家真正需要的四样——
 * 建议版本、从哪拿（站点 + 项目 id + 版本 id）、该比对的哈希、放进哪个目录。缺了这四样，
 * 「缺依赖」这三个字只能靠玩家自己猜仓库。
 *
 * <p>三条判据各钉一个方向：①一件制品缺三件依赖时，报告必须逐条给出全部字段（不许合并成一句）；
 * ②来源清单没收录时，那一栏写「未收录」并说明本应写什么，<b>不许编项目号或版本号</b>；
 * ③拼出来的「指路」必须直接过 {@link RefusalLine} 的四段式校验——报告与对外文本是同一句，不是两份。
 */
class MissingDependencyPlanTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends");
    private static final String CLOTH_SHA = "a".repeat(63) + "1";

    private static final DependencySupplyIndex INDEX = DependencySupplyIndex.of(List.of(
            new DependencySupplyIndex.Entry(
                    "cloth-config",
                    DependencySupplyIndex.Source.MODRINTH,
                    "9s6osm5g",
                    "XyZ12",
                    "11.2.1",
                    CLOTH_SHA,
                    1_203_456L,
                    "cloth-config-11.2.1-fabric.jar",
                    Optional.of("https://modrinth.com/mod/cloth-config/version/XyZ12")),
            // 有候选、但一条都不落在声明范围里：建议版本必须说「换一版」，不许让步建议
            new DependencySupplyIndex.Entry(
                    "sodium",
                    DependencySupplyIndex.Source.MODRINTH,
                    "AANobbMI",
                    "old01",
                    "0.4.0",
                    "b".repeat(64),
                    900_000L,
                    "sodium-0.4.0.jar"),
            new DependencySupplyIndex.Entry(
                    "sodium",
                    DependencySupplyIndex.Source.MODRINTH,
                    "AANobbMI",
                    "old02",
                    "0.4.9",
                    "c".repeat(64),
                    901_000L,
                    "sodium-0.4.9.jar")));

    /**
     * 一件制品缺三件依赖：报告逐条给出「谁在依赖它 / 建议版本 / 来源 / 哈希 / 目标目录」。
     *
     * <p>三个缺口刻意选成三种不同的建议依据：清单命中、清单有候选但都不在范围内、清单完全没收录。
     */
    @Test
    void threeMissingDependenciesEachGetAnInstallableEntry() {
        UmIr.Mod mod = needy(
                required("cloth-config", ">=11.0.0"),
                required("sodium", "[0.5.0]"),
                required("nowhere", ""));
        List<LoadRefusal> refusals = refusalsOf(mod);
        assertEquals(3, refusals.size(), () -> "夹具应当产出三条缺件判决: " + refusals);

        List<MissingDependencyPlan.Need> needs = MissingDependencyPlan.of(refusals, List.of(mod), INDEX);
        assertEquals(
                List.of("cloth-config", "nowhere", "sodium"),
                needs.stream().map(MissingDependencyPlan.Need::missingModId).toList(),
                "条目按 modid 排序：报表不许因遍历顺序不同而变");

        MissingDependencyPlan.Need cloth = needOf(needs, "cloth-config");
        assertEquals(1, cloth.requiredBy().size(), "谁在依赖它必须写清，且不许重复计数");
        assertEquals("needy.jar", cloth.requiredBy().get(0).artifact(), "制品名是玩家在 mods 目录里看到的那个");
        assertEquals("needy", cloth.requiredBy().get(0).modId());
        assertEquals(Optional.of(">=11.0.0"), cloth.requiredBy().get(0).range());
        assertEquals("fabric.mod.json#/depends", cloth.requiredBy().get(0).pointer(),
                "声明位置要能回原文，否则复核者只能重扫一遍制品");
        assertEquals("11.2.1", cloth.suggestedVersion(), "清单命中的那一版要写具体版本号");
        assertEquals(Optional.of(CLOTH_SHA), cloth.supply().map(DependencySupplyIndex.Entry::sha256),
                "来源必须带哈希：没有哈希的条目报告得出来、下载不了");
        assertEquals("mods/", cloth.targetDirectory(), "目标目录不许留空，也不许替玩家猜绝对路径");
        assertTrue(cloth.installLine().contains("放进 mods/"), cloth.installLine());
        assertTrue(cloth.installLine().contains("sha256=" + CLOTH_SHA), cloth.installLine());

        MissingDependencyPlan.Need sodium = needOf(needs, "sodium");
        assertTrue(sodium.supply().isEmpty(), "清单里的 0.4.x 不落在 [0.5.0] 里，不许拿来当建议");
        assertTrue(sodium.suggestedVersion().contains("[0.5.0]"), sodium.suggestedVersion());
        assertTrue(sodium.supplyNote().contains("都没有一条通过范围求值") || sodium.supplyNote().contains("没有一条"),
                "有候选但不合范围时要说清是哪一档，不许混成「未收录」: " + sodium.supplyNote());

        MissingDependencyPlan.Need nowhere = needOf(needs, "nowhere");
        assertTrue(nowhere.supply().isEmpty(), "清单没收录就没有来源");
        assertEquals("任一版本", nowhere.suggestedVersion(), "未声明范围时不许编一个版本号");
        assertTrue(nowhere.supplyNote().contains("project id"), "未收录时要说清这一栏本应写什么: " + nowhere.supplyNote());
        assertFalse(nowhere.installLine().contains("project="), "未收录时不许出现一个编出来的项目号");
    }

    /** 渲染出的每一段都要能被玩家照着抄：三段文本各出现一次，且都带目标目录。 */
    @Test
    void renderedReportCarriesEveryFieldForEveryNeed() {
        UmIr.Mod mod = needy(required("cloth-config", ">=11.0.0"), required("nowhere", ""));
        List<MissingDependencyPlan.Need> needs =
                MissingDependencyPlan.of(refusalsOf(mod), List.of(mod), INDEX);
        String rendered = MissingDependencyPlan.render(needs);

        assertTrue(rendered.startsWith("缺少 2 件必需依赖"), rendered);
        assertEquals(2, rendered.split("need=", -1).length - 1, "一件缺失一条 need=，不许合并: " + rendered);
        for (String field : List.of("谁在依赖它:", "建议版本:", "来源:", "校验和:", "目标目录:", "照装:")) {
            assertEquals(2, countOccurrences(rendered, field), field + " 必须每条缺失都给一次: " + rendered);
        }
        assertTrue(rendered.contains("目标目录: mods/"), rendered);
    }

    /** 同一条缺失被两件制品声明时合并成一条：分开列会给出两条互相矛盾的安装指令，而玩家只能装一份。 */
    @Test
    void sameMissingIdDeclaredByTwoArtifactsIsOneEntry() {
        UmIr.Mod first = needy("needy", "1.0.0", required("cloth-config", ">=11.0.0"));
        UmIr.Mod second = needy("neeedy", "2.0.0", required("cloth-config", ">=11.1.0"));
        List<LoadRefusal> refusals = refusalsOf(first, second);

        List<MissingDependencyPlan.Need> needs =
                MissingDependencyPlan.of(refusals, List.of(first, second), INDEX);

        assertEquals(1, needs.size(), "同一个 id 只该有一条照装指令: " + needs);
        assertEquals(2, needs.get(0).requiredBy().size(), "谁在依赖它必须是全员，不是先到的那一件");
        assertEquals(
                List.of("needy.jar", "neeedy.jar"),
                needs.get(0).requiredBy().stream().map(MissingDependencyPlan.Requirer::artifact).toList(),
                "两件制品都要列出来，按制品名排序");
        assertEquals("11.2.1", needs.get(0).suggestedVersion(), "建议版本必须同时满足两条声明范围");
    }

    /**
     * 拼出来的「指路」直接过四段式校验：环境类的指路必须点出「装哪一个」。
     *
     * <p>这条把报告与对外文本钉成同一句。两处各写一份时，报告里写了版本与哈希、判决行却还是
     * 「把被要求的模组装进同一个加载集合」——玩家读到哪一句取决于他先看哪个面。
     */
    @Test
    void installableFixTextPassesTheFourPartContract() {
        UmIr.Mod mod = needy(required("cloth-config", ">=11.0.0"));
        List<LoadRefusal> refusals = refusalsOf(mod);
        LoadRefusal refusal = refusals.get(0);
        MissingDependencyPlan.Need need = MissingDependencyPlan.of(refusals, List.of(mod), INDEX).get(0);

        String evidence = "本次加载集合里查过 " + List.of("needy.jar").size() + " 件制品，"
                + "供应清单条目 " + INDEX.size() + " 条，命中 " + (need.supply().isPresent() ? 1 : 0) + " 条";
        String line = RefusalLine.format(
                new RefusalLine.Record(
                        "REFUSED needy.jar",
                        refusal.code(),
                        refusal.clause(),
                        refusal.subject(),
                        evidence,
                        need.fixText()),
                refusal.attribution());

        assertTrue(line.contains("装 cloth-config 11.2.1，放进 mods/"), line);
        assertTrue(line.contains("sha256="), "指路里要带校验和，玩家才能自己核对: " + line);
        assertTrue(line.contains("ENVIRONMENT/" + Refusals.DEPENDENCY_MISSING), line);
    }

    /** 没有缺件时给空串：调用方据此不印这一节，而不是印一个空标题。 */
    @Test
    void noMissingDependenciesRendersNothing() {
        assertEquals("", MissingDependencyPlan.render(List.of()));
        assertEquals(List.of(), MissingDependencyPlan.of(List.of(), List.of(needy()), INDEX));
    }

    /** 空目标目录是记账错误，不是「按默认处理」：少这一栏，玩家不知道该往哪儿放。 */
    @Test
    void blankTargetDirectoryIsRejected() {
        UmIr.Mod mod = needy(required("nowhere", ""));
        List<LoadRefusal> refusals = refusalsOf(mod);
        assertThrows(
                IllegalArgumentException.class,
                () -> MissingDependencyPlan.of(refusals, List.of(mod), INDEX, " "));
    }

    /** 清单条目缺哈希：在读取时拒绝。没有哈希的条目可以报告、不能下载，两种混在一张表里读者分不出来。 */
    @Test
    void supplyIndexRejectsEntriesWithoutHash() {
        String json = """
                {"indexVersion": 1, "entries": [
                  {"modId": "nowhere", "source": "modrinth", "projectId": "abc", "versionId": "v1",
                   "version": "1.0.0", "sha256": "", "sizeBytes": 12, "fileName": "nowhere-1.0.0.jar"}
                ]}
                """;
        IllegalArgumentException broken = assertThrows(
                IllegalArgumentException.class, () -> DependencySupplyIndex.parse(json, "test.json"));
        assertTrue(broken.getMessage().contains("sha256"), broken.getMessage());
    }

    /** 站点认不出来就拒绝：猜站点会把玩家引到错的来源。 */
    @Test
    void supplyIndexRejectsUnknownSource() {
        String json = """
                {"indexVersion": 1, "entries": [
                  {"modId": "nowhere", "source": "planetminecraft", "projectId": "abc", "versionId": "v1",
                   "version": "1.0.0", "sha256": "%s", "sizeBytes": 12, "fileName": "nowhere-1.0.0.jar"}
                ]}
                """.formatted("d".repeat(64));
        IllegalArgumentException broken = assertThrows(
                IllegalArgumentException.class, () -> DependencySupplyIndex.parse(json, "test.json"));
        assertTrue(broken.getMessage().contains("source"), broken.getMessage());
    }

    /** 清单格式版本不同就拒绝：静默按旧版读会把新字段当成不存在。 */
    @Test
    void supplyIndexRejectsUnknownFormatVersion() {
        String json = """
                {"indexVersion": 2, "entries": []}
                """;
        IllegalArgumentException broken = assertThrows(
                IllegalArgumentException.class, () -> DependencySupplyIndex.parse(json, "test.json"));
        assertTrue(broken.getMessage().contains("indexVersion"), broken.getMessage());
    }

    /** 清单读进来的条目按版本从新到旧排：候选先后要确定，否则同一份清单两次跑出两个建议。 */
    @Test
    void supplyIndexSortsCandidatesNewestFirst() {
        List<String> versions = INDEX.find("sodium").stream()
                .map(DependencySupplyIndex.Entry::version)
                .toList();
        assertEquals(List.of("0.4.9", "0.4.0"), versions);
        assertEquals(3, INDEX.size());
        assertEquals(List.of("cloth-config", "sodium"), INDEX.modIds());
    }

    private static MissingDependencyPlan.Need needOf(List<MissingDependencyPlan.Need> needs, String missingModId) {
        return needs.stream()
                .filter(need -> need.missingModId().equals(missingModId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("报告里没有 " + missingModId + ": " + needs));
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int at = text.indexOf(token);
        while (at >= 0) {
            count++;
            at = text.indexOf(token, at + token.length());
        }
        return count;
    }

    private static List<LoadRefusal> refusalsOf(UmIr.Mod... mods) {
        List<UmIr.Mod> loaded = List.of(mods);
        DependencyGraph.Verdict verdict = DependencyGraph.resolve(
                        loaded,
                        new DependencySources(DependencySources.loadedOnly(loaded).candidates(), Map.of(), true))
                .verdict();
        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict, () -> "必须被拒绝: " + verdict);
        for (LoadRefusal refusal : refused.refusals()) {
            assertInstanceOf(
                    Attribution.EnvironmentFact.class,
                    refusal.attribution(),
                    "夹具只该产出环境缺件: " + refusal.code());
        }
        return refused.refusals();
    }

    private static UmIr.Mod needy(UmIr.Dependency... dependencies) {
        return needy("needy", "1.0.0", dependencies);
    }

    private static UmIr.Mod needy(String modId, String version, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(
                        modId + ".jar", "0".repeat(56) + String.format("%08x", modId.hashCode()), 128L),
                new UmIr.Identity(modId, version, null),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }

    private static UmIr.Dependency required(String modId, String range) {
        return new UmIr.Dependency(
                modId, UmIr.DependencyKind.REQUIRED, range.isEmpty() ? null : range, ORIGIN);
    }
}
