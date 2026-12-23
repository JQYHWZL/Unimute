package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.contract.RefusalCodesExport;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 玩家可见文案的口吻闸门（XKX-91）：主语只能是「加载器」「模组」「游戏」，不许出现第一人称。
 *
 * <p><b>为什么要有这道闸门</b>：玩家面前的是加载器这个软件，不是写它的团队。文案里出现「我们」，
 * 归因就从「哪个软件、哪个模组出了什么问题」滑成「谁出来认个错」——玩家读不出该找谁，模组作者也
 * 收不到可修的信息。2026-12-06 实测 {@code docs/refusal-codes.json} 的 125 条中文提示里有 83 条
 * 带着「我们…」；一次改完不等于以后不再长回来，所以规则要落成断言，而不是落成一次性的公共编辑。
 *
 * <p><b>扫哪几处</b>（都在玩家真的会读到的路径上）：
 *
 * <ol>
 *   <li>{@link CodeLabels} 的 <b>人话</b>（{@link CodeLabels.Label#player()}）——屏幕上那一句；</li>
 *   <li>{@link CodeLabels} 的 <b>指路</b>（{@link CodeLabels.Label#fix()}）——同一页「下一步」那一段，
 *       {@code RefusalLine} 把它原样印给玩家；</li>
 *   <li>落盘的 {@code docs/refusal-codes.json} 的 {@code zh_hint}——IDE 侧与启动器读的就是它。
 *       前两处已经覆盖生成源，这一处防的是「只手改产物」与「产物与源分叉」。</li>
 * </ol>
 *
 * <p><b>不扫哪些</b>：内部 javadoc、注释、交接纸、证据段与诊断串。那些是给开发者读的，
 * 在里面写「我们」是正常的；把闸门铺到那里只会迫使人改注释，换不来一句玩家读得懂的话。
 *
 * <p><b>为什么要带反例</b>：只做正例的闸门，通常是从没触发过的那一边——它绿着，也可能是因为它根本没在扫。
 * 所以这里另有一条用例，故意塞四句第一人称，要求闸门逐句点名。
 */
class PlayerFacingCopyVoiceTest {

    /** 台账族的 kind。它的说明在 detail 里，不在 zh_hint：界的另一侧是「我们与开发者读到的」。 */
    private static final String LEDGER_KIND = "ledger";

    /** 崩溃族的 kind：它的文案与归因都在 HostCodes 自己那张表里，不在 CodeLabels（那张表是拒绝码的文案面）。 */
    private static final String CRASH_KIND = "crash";

    /** 玩家可见文案里不许出现的第一人称。判据是词，不是「我」字——「你会看到」这类第二人称是正常的。 */
    private static final List<String> FIRST_PERSON = List.of("我们", "我方", "咱们", "本宿主");

    /** 表缩水到这个数以下，说明闸门扫的是空集合：「没扫到」会被误读成「没问题」。 */
    private static final int MIN_LABELS = 100;

    @Test
    void everyPlayerHintSpeaksInThirdPerson() {
        Map<String, String> hints = playerHints();
        // 扫的码集合必须**就是** CodeLabels 全量：尺寸下限抓的是「表读空」，抓不到「漏了某一条码」——
        // 少扫一条码时闸门照样全绿，而那一条的文案从此没人看过。两边都由产品同一个函数给。
        assertEquals(
                new java.util.TreeSet<>(CodeLabels.all()),
                new java.util.TreeSet<>(hints.keySet()),
                "闸门扫的码集合与 CodeLabels 全量不一致（少一条就是漏扫一个码）");
        requireSomethingWasScanned(hints);
        requireThirdPerson(hints);
    }

    @Test
    void everyPlayerFixSpeaksInThirdPerson() {
        Map<String, String> fixes = playerFixes();
        assertEquals(
                new java.util.TreeSet<>(CodeLabels.all()),
                new java.util.TreeSet<>(fixes.keySet()),
                "闸门扫的码集合与 CodeLabels 全量不一致（少一条就是漏扫一个码）");
        requireSomethingWasScanned(fixes);
        requireThirdPerson(fixes);
    }

    @Test
    void theCommittedCodeTableSpeaksInThirdPerson() throws Exception {
        Path table = Path.of(RefusalCodesExport.PATH);
        assertTrue(Files.isRegularFile(table), "缺少 " + RefusalCodesExport.PATH + "：机器可读码表不在，闸门扫不到玩家实际读到的那份文案");
        JsonNode entries = new ObjectMapper()
                .readTree(Files.readString(table, StandardCharsets.UTF_8))
                .path("entries");
        assertTrue(entries.isArray() && entries.size() >= MIN_LABELS, "码表条目数异常：" + entries.size());
        Map<String, String> hints = new LinkedHashMap<>();
        for (JsonNode entry : entries) {
            if (LEDGER_KIND.equals(entry.path("kind").asText())) {
                // 台账码的说明在 detail 里，不在 zh_hint：那个字段是「玩家读到的那句话」，
                // 台账写的是「目标成员命中多条，无法判定落点」这类开发者措辞。缺席必须被点名，
                // 不能让 asText() 读成空串后「扫了但什么也没扫到」。
                assertFalse(entry.path("detail").asText().isBlank(), "台账条目必须有 detail：" + entry);
                continue;
            }
            assertFalse(entry.path("zh_hint").asText().isBlank(), "标签族条目必须有 zh_hint：" + entry);
            hints.put(entry.path("code").asText(), entry.path("zh_hint").asText());
        }
        requireThirdPerson(hints);
    }

    /**
     * 五个字段**逐条回到各自的唯一来源**，不只是比 zh_hint。
     *
     * <p>写这条的理由是一次真实事故：重渲染器漏了枚举末位常量，把
     * {@code STATIC_MEMBER_PATCH_UNAVAILABLE} 的 {@code kind} 从 {@code gap} 静默改成了 {@code refusal}——
     * 条数没变、顺序没变、只有一个字段改了，肉眼看 diff 只盯着中文文案根本看不见。
     * 「与 HEAD 逐条相等」是评审时的比对（一次性），能长期站住的是这条：**每个字段都必须等于生成它的那个来源**，
     * 于是任何一侧漂移（渲染器、词表、码表）都会在同一个地方红。
     */
    @Test
    void everyEntryFieldEqualsTheSourceThatOwnsIt() throws Exception {
        Path table = Path.of(RefusalCodesExport.PATH);
        JsonNode entries = new ObjectMapper()
                .readTree(Files.readString(table, StandardCharsets.UTF_8))
                .path("entries");
        // 来源必须与生成器**同一个**：导出面判缺口族用的是 `CapabilityGapCodes.all()`（已排除
        // `NOT_A_CAPABILITY_GAP` 里那几枚模组侧的码，逻辑审计 D-05）。用 `values()` 当来源会把
        // 那七枚的期望 kind 钉成 `gap`，导出面按 `kind=refusal` 写出来时这条用例就红——错的是期望值。
        java.util.Set<String> gapCodes = new java.util.HashSet<>(CapabilityGapCodes.all());
        Map<String, String> drift = new LinkedHashMap<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        java.util.Set<String> ledgerSeen = new java.util.LinkedHashSet<>();
        java.util.Set<String> crashSeen = new java.util.LinkedHashSet<>();
        for (JsonNode entry : entries) {
            String code = entry.path("code").asText();
            seen.add(code);
            if (CRASH_KIND.equals(entry.path("kind").asText())) {
                // 崩溃码的来源是 HostCodes：玩家那句进 zh_hint、归因进 detail，两处都逐字对回那张表。
                crashSeen.add(code);
                expect(drift, code, "zh_hint", entry.path("zh_hint").asText(),
                        dev.unimute.failure.HostCodes.describe(code).orElseThrow(() -> new AssertionError(
                                "崩溃码没有玩家文案：" + code)));
                expect(drift, code, "detail", entry.path("detail").asText(),
                        dev.unimute.failure.HostCodes.attribution(code).orElseThrow(() -> new AssertionError(
                                "崩溃码没有归因：" + code)));
                expect(drift, code, "kind", entry.path("kind").asText(), CRASH_KIND);
                continue;
            }
            if (LEDGER_KIND.equals(entry.path("kind").asText())) {
                // 台账族没有标签（CodeLabels 里查不到它，这是刻意的：台账码不是玩家文案）。
                // 它的唯一来源是 LedgerCodes#describe，字段是 detail。
                ledgerSeen.add(code);
                expect(drift, code, "detail", entry.path("detail").asText(),
                        LedgerCodes.describe(code).orElseThrow(() -> new AssertionError(
                                "台账码没有说明文案：" + code)));
                expect(drift, code, "kind", entry.path("kind").asText(), LEDGER_KIND);
                continue;
            }
            CodeLabels.Label label = CodeLabels.require(code);
            expect(drift, code, "kind", entry.path("kind").asText(), gapCodes.contains(code) ? "gap" : "refusal");
            // 归属那一栏是 Optional：产物里只在**有归属**时才写 category/clause（RefusalCodesExport 的
            // writer 就是这么分支的），按定义算不出的那几条这两个键根本不存在——asText() 给空串。
            // 所以这里比的是「产物该长什么样」，不是「折出来的名字」。
            expect(drift, code, "category", entry.path("category").asText(),
                    label.owner().map(CodeLabels.Owner::name).orElse(""));
            // clause 与 category 是两列：无归属的码（按定义算不出归属）仍然带契约条款，
            // 所以这里不比「有没有归属」，直接比表里的条款原文。
            expect(drift, code, "clause", entry.path("clause").asText(), label.clause());
            expect(drift, code, "zh_hint", entry.path("zh_hint").asText(), label.player());
        }
        assertTrue(drift.isEmpty(), "码表字段与它的来源不一致（码.字段=产物值→来源值）：" + drift);
        // 分区不在这里反推：直接问产品那一个判据（{@code kindOf}）。「台账集合 = 台账码 − 标签码」
        // 那种反推是第二份判据，两边一旦分叉就互相告状——这个项目已经吃过这个形态的亏。
        java.util.Set<String> expectedLedger = new java.util.TreeSet<>();
        java.util.Set<String> expectedLabelled = new java.util.TreeSet<>();
        for (String code : seen) {
            String kind = dev.unimute.contract.RefusalCodesExport.kindOf(code);
            if (CRASH_KIND.equals(kind)) {
                continue;
            }
            if (LEDGER_KIND.equals(kind)) {
                expectedLedger.add(code);
            } else {
                expectedLabelled.add(code);
            }
        }
        // 导出面实际落进标签族的那些码 = 全集 − 台账族 − 崩溃族（后者各自有自己的来源表）。
        java.util.Set<String> seenLabelled = new java.util.TreeSet<>(seen);
        seenLabelled.removeAll(ledgerSeen);
        seenLabelled.removeAll(crashSeen);
        assertEquals(expectedLedger, new java.util.TreeSet<>(ledgerSeen),
                "台账族的划分必须与产品分区判据一致（重叠码按标签族导出，不在这里重复出现）");
        assertEquals(expectedLabelled, new java.util.TreeSet<>(seenLabelled),
                "标签族的划分必须与产品分区判据一致");
        // 重叠码（标签表 ∩ 台账表）只许出现一条记录：导出面一条，不是两条。
        java.util.Map<String, Integer> occurrences = new java.util.LinkedHashMap<>();
        for (JsonNode entry : entries) {
            occurrences.merge(entry.path("code").asText(), 1, Integer::sum);
        }
        java.util.List<String> duplicated = occurrences.entrySet().stream()
                .filter(e -> e.getValue() > 1).map(java.util.Map.Entry::getKey).toList();
        assertTrue(duplicated.isEmpty(), "这些码在导出面出现了不止一条记录：" + duplicated);
    }

    private static void expect(Map<String, String> drift, String code, String field, String actual, String expected) {
        if (!expected.equals(actual)) {
            drift.put(code + "." + field, actual + " → " + expected);
        }
    }

    /** 反例①：四句第一人称必须被逐句点名，四个词一个都不许漏。 */
    @Test
    void aPlantedFirstPersonSentenceIsReported() {
        Map<String, String> planted = new LinkedHashMap<>();
        planted.put("PLANTED_WE", "我们解析不到目标；游戏可以继续，那条放宽不会生效。");
        planted.put("PLANTED_OUR_SIDE", "我方还在核算这条声明。");
        planted.put("PLANTED_US", "咱们先把这一条跳过。");
        planted.put("PLANTED_HOST", "本宿主暂时不处理这种注入端点。");

        Map<String, List<String>> found = firstPersonHits(planted);
        assertEquals(4, found.size(), "四句都带第一人称，闸门必须四句都点名，实际：" + found);
        assertTrue(found.get("PLANTED_WE").contains("我们"), "必须点名具体那个词：" + found);
        assertTrue(found.get("PLANTED_OUR_SIDE").contains("我方"), "必须点名具体那个词：" + found);
        assertTrue(found.get("PLANTED_US").contains("咱们"), "必须点名具体那个词：" + found);
        assertTrue(found.get("PLANTED_HOST").contains("本宿主"), "必须点名具体那个词：" + found);
    }

    /** 反例②：把塞进来的句子交给真正的断言，它必须红，并且报错里带上那个码。 */
    @Test
    void theGateItselfFailsOnAPlantedSentence() {
        AssertionError failure = assertThrows(
                AssertionError.class,
                () -> requireThirdPerson(Map.of("PLANTED_WE", "我们解析不到目标；游戏可以继续，那条放宽不会生效。")),
                "第一人称漏过去说明闸门只做了正例那一边");
        assertTrue(failure.getMessage().contains("PLANTED_WE"), "失败信息要点名是哪个码：" + failure.getMessage());
        assertTrue(failure.getMessage().contains("我们"), "失败信息要点名是哪个词：" + failure.getMessage());
    }

    /** 正例：第三方口吻的句子不许被误判（闸门只抓第一人称，不抓「模组」「加载器」这些合法主语）。 */
    @Test
    void thirdPersonSentencesPassTheGate() {
        Map<String, String> clean = new LinkedHashMap<>();
        clean.put("CLEAN_LOADER", "这个模组的一条访问转换规则，加载器解析不到目标；游戏可以继续，那条放宽不会生效。");
        clean.put("CLEAN_MOD", "这个模组没有加载器能读懂的描述文件，因此装不上；这是模组本身的问题，请向该模组作者报告。");
        clean.put("CLEAN_CONFLICT", "两个模组都想独占同一类功能的实现，两件互相冲突，无法同时加载；去掉其中一个再启动。");
        assertTrue(firstPersonHits(clean).isEmpty(), "第三方口吻被判成第一人称：" + firstPersonHits(clean));
        requireThirdPerson(clean);
    }

    /**
     * 两向闸门②：**证据文本里的第一人称不许被误拦**。
     *
     * <p>界线是「玩家读到的」与「我们和开发者读到的」：{@code player} / {@code fix} / {@code zh_hint} 属前者，
     * {@code clause} / {@code detail}、日志与 trace 属后者。证据段里那句「我们答 1.20.1」是登记的原始口径，
     * 把它算进扫描域等于逼人改证据——证据一改，trace 就比不了分歧，那比漏拦一段文案更贵。
     *
     * <p>所以这条用例取同一个码：它的证据段带「我们」，而同一件的 {@code player}/{@code fix} 必须通过闸门。
     * 两个方向都由这一条钉住——只做正例，闸门可能是「根本没扫到」才绿的。
     */
    @Test
    void evidenceTextMayKeepTheFirstPerson() {
        CodeLabels.Label label = CodeLabels.require(Refusals.TARGET_VERSION_MISMATCH);
        String evidence = "制品写 \"[1.21,1.22)\"，我们答 1.20.1；查过 fabric.mod.json#/depends/minecraft";

        // `format` 要 attribution：归属只由产出点按证据算，本表的 owner 只做交叉校验。
        // 「制品声明了别的 MC 版本」的证据形态是 SingleModArtifact（能定位到这一件制品内部），
        // 与 TARGET_VERSION_MISMATCH 登记的 MOD_DEFECT 一致——不一致的话 require 会当场抛。
        String rendered = RefusalLine.format(new RefusalLine.Record(
                "REFUSED examplemod-1.21.0.jar",
                Refusals.TARGET_VERSION_MISMATCH,
                label.clause(),
                "examplemod",
                evidence,
                label.fix()),
                new Attribution.SingleModArtifact("examplemod", "forge-1.21.0",
                        java.util.List.of("META-INF/mods.toml#dependencies.minecraftVersion")));

        assertTrue(rendered.contains(evidence), "证据段必须原样保留，不许被文案闸门改写：" + rendered);
        assertTrue(
                firstPersonHits(Map.of("EVIDENCE", evidence)).containsKey("EVIDENCE"),
                "证据文本确实带着第一人称——否则下面那条「闸门放行」只是因为它没扫到");
        assertTrue(
                firstPersonHits(Map.of("SAME_CODE_PLAYER", label.player(), "SAME_CODE_FIX", label.fix())).isEmpty(),
                "证据段里的第一人称被算进了玩家门面的扫描域：" + label.player() + " / " + label.fix());
    }

    private static Map<String, List<String>> firstPersonHits(Map<String, String> byCode) {
        Map<String, List<String>> offending = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : byCode.entrySet()) {
            List<String> words = new ArrayList<>();
            for (String word : FIRST_PERSON) {
                if (entry.getValue().contains(word)) {
                    words.add(word);
                }
            }
            if (!words.isEmpty()) {
                offending.put(entry.getKey(), words);
            }
        }
        return offending;
    }

    /**
     * 尺寸下限单列一条断言：它抓的是「表缩水或读空」，不是「有第一人称」。
     * 两者混在一条里，反例用例会以一个不相干的理由变红——闸门自己先假红，就没人信它的红。
     */
    private static void requireSomethingWasScanned(Map<String, String> byCode) {
        assertTrue(byCode.size() >= MIN_LABELS, "文案来源只有 " + byCode.size() + " 条，闸门扫不到东西等于没扫");
    }

    private static void requireThirdPerson(Map<String, String> byCode) {
        Map<String, List<String>> offending = firstPersonHits(byCode);
        assertTrue(offending.isEmpty(),
                "玩家可见文案里还有第一人称，主语只能是「加载器」「模组」「游戏」（码 → 命中的词）：" + offending);
    }

    private static Map<String, String> playerHints() {
        Map<String, String> hints = new LinkedHashMap<>();
        for (String code : CodeLabels.all()) {
            hints.put(code, CodeLabels.require(code).player());
        }
        return hints;
    }

    private static Map<String, String> playerFixes() {
        Map<String, String> fixes = new LinkedHashMap<>();
        for (String code : CodeLabels.all()) {
            fixes.put(code, CodeLabels.require(code).fix());
        }
        return fixes;
    }
}
