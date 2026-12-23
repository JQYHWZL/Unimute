package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.LedgerCodes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * {@code docs/refusal-codes.json} 的守门用例：机器可读码表不许成为第二套词表。
 *
 * <p>三个方向，缺一个这份文件就会静默分叉：
 *
 * <ol>
 *   <li><b>表 → JSON</b>：{@link CodeLabels} 里每个码都必须出现在 JSON 里。缺一个，IDE 侧就取不到那句中文，
 *       而日志里那句话还在——同一个码两处说法；</li>
 *   <li><b>JSON → 表</b>：JSON 里每个码都必须能在表里查到。多一个，就是有人在别处手写了词条；</li>
 *   <li><b>字节相等</b>：仓内文件必须与 {@link RefusalCodesExport#json()} 逐字节相同。改了表却不重新生成，
 *       这一条会红——它是唯一能拦住「表动过、产物没动」的检查。</li>
 * </ol>
 */
class RefusalCodesExportTest {

    private static final Path REFUSAL_CODES = Path.of(RefusalCodesExport.PATH);

    @Test
    void everyLabelledCodeIsExported() throws Exception {
        Set<String> exported = exportedCodes();
        Set<String> missing = new TreeSet<>(new LinkedHashSet<>(CodeLabels.all()));
        missing.removeAll(exported);
        assertTrue(missing.isEmpty(), "这些码在码表里有标签、却没进 refusal-codes.json：" + missing);
    }

    /**
     * 导出面不许凭空造码：导出的每一个码都必须能在一张**源表**里查到，并且要能说出是哪一张。
     *
     * <p>判据从「只认 CodeLabels」扩到「认四张源表」，覆盖面是变大而不是变小：此前台账码靠一条
     * {@code if (LedgerCodes.isLedgerCode(code)) continue;} 直接跳过、崩溃码根本没有去处，于是
     * 「这个码是从哪儿来的」这个问题对三族里的一半码无解。现在每个码都被问到，而且答案必须落在一族上。
     *
     * <p>配套的负例在 {@link #aCodeOutsideAllFourTablesIsRejected()}：只加正面判据等于把「不许造码」
     * 这条闸门关掉——那正是这一族最容易犯的错。
     */
    @Test
    void everyExportedCodeResolvesInTheTable() throws Exception {
        Set<String> extra = new TreeSet<>();
        for (String code : exportedCodes()) {
            if (sourceTableOf(code).isEmpty()) {
                extra.add(code);
            }
        }
        assertTrue(extra.isEmpty(),
                "refusal-codes.json 里这些码在四张源表（Refusals / CapabilityGapCodes / HostCodes / LedgerCodes）里都没有："
                        + extra + " —— 导出面里的每个码都必须有声明处，凭空造码在这里拦下");
    }

    /**
     * 负例：四张表里都没有的名字必须被拒，且失败行点名它是哪个名字。
     *
     * <p>没有这一条，上面那条判据就只是「我们扫过一遍」——扫描判据的形制永远是「先证明它会响」。
     */
    @Test
    void aCodeOutsideAllFourTablesIsRejected() {
        String invented = "NOT_A_CODE_IN_ANY_TABLE_7C1";
        assertTrue(sourceTableOf(invented).isEmpty(), "夹具本身要确实不在四张表里，否则这条负例是假绿");
        IllegalStateException refused = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> RefusalCodesExport.kindOf(invented),
                "四张表都没有的名字必须被拒（这是「导出面不许造码」那条判据的负例）");
        assertTrue(refused.getMessage().contains(invented), "失败行要点名是哪个名字：" + refused.getMessage());
    }

    /**
     * 这个名字落在哪张源表：{@code refusal} / {@code gap} / {@code crash} / {@code ledger}，都不是则空。
     *
     * <p>四张表的判读只此一处：上面的正例、下面的负例、以及 {@code kindOf} 的分区都用同一份判据，
     * 两处各写一套迟早分叉。
     */
    private static java.util.Optional<String> sourceTableOf(String code) {
        if (dev.unimute.failure.Refusals.declaredCodes().contains(code)) {
            return java.util.Optional.of("refusal");
        }
        for (CapabilityGapCodes.Code candidate : CapabilityGapCodes.Code.values()) {
            if (candidate.code().equals(code)) {
                return java.util.Optional.of("gap");
            }
        }
        if (dev.unimute.failure.HostCodes.isRegistered(code)) {
            return java.util.Optional.of("crash");
        }
        if (LedgerCodes.isLedgerCode(code)) {
            return java.util.Optional.of("ledger");
        }
        // 引导链那一族：与 Refusals 同族（带码拒绝 + 非零退出），只是印在失败窗口上。
        for (dev.unimute.boot.BootCode boot : dev.unimute.boot.BootCode.values()) {
            if (boot.name().equals(code)) {
                return java.util.Optional.of("refusal");
            }
        }
        return java.util.Optional.empty();
    }

    @Test
    void committedFileIsExactlyTheGeneratedText() throws Exception {
        assertTrue(Files.isRegularFile(REFUSAL_CODES),
                "缺少 " + RefusalCodesExport.PATH + "：它是码表的机器可读产物，release 打包要收它");
        String committed = Files.readString(REFUSAL_CODES, StandardCharsets.UTF_8);
        assertEquals(RefusalCodesExport.json(), committed,
                "码表与产物不一致：改了 CodeLabels 就必须重新生成 " + RefusalCodesExport.PATH);
    }

    @Test
    void everyEntryCarriesTheFieldsItsFamilyHas() throws Exception {
        JsonNode root = new ObjectMapper().readTree(Files.readString(REFUSAL_CODES, StandardCharsets.UTF_8));
        JsonNode entries = root.path("entries");
        assertTrue(entries.isArray() && entries.size() > 0, "entries 必须是非空数组");
        for (JsonNode entry : entries) {
            for (String field : new String[] {"code", "kind"}) {
                assertTrue(entry.hasNonNull(field), "条目缺字段 " + field + "：" + entry);
                assertFalse(entry.path(field).asText().isBlank(), "字段 " + field + " 是空白：" + entry);
            }
            String kind = entry.path("kind").asText();
            switch (kind) {
                case "refusal", "gap" -> {
                    for (String field : new String[] {"clause", "zh_hint"}) {
                        assertTrue(entry.hasNonNull(field), kind + " 条目缺字段 " + field + "：" + entry);
                        assertFalse(entry.path(field).asText().isBlank(), "字段 " + field + " 是空白：" + entry);
                    }
                    // category 是「谁的锅」那一列。有一档码按定义算不出归属（素材不全算我们、
                    // 真落空算模组，两处判定），它们在标签里留空——豁免名单**只从 CodeLabels 读**，
                    // 不在这里写死码名：写死就多出一份白名单，两处迟早分叉。
                    // 两种情形分开报：有归属却没导出 category（导出漏了）与白名单码带了 category（洗了归属）。
                    boolean whitelisted = CodeLabels.emptyOwnerCodes().contains(entry.path("code").asText());
                    boolean carriesCategory = entry.hasNonNull("category");
                    if (whitelisted) {
                        assertFalse(carriesCategory,
                                "这个码按定义算不出归属（在空 owner 白名单里），导出的 category 却是 " 
                                        + entry.path("category").asText() + "——等于替它挑了一档：" + entry);
                    } else {
                        assertTrue(carriesCategory,
                                kind + " 条目有归属却没导出 category（导出漏了那一列）：" + entry);
                    }
                    assertFalse(entry.has("detail"), "标签族条目不该带 detail：" + entry);
                }
                case "ledger" -> {
                    // 台账码没有归属方、也没有契约条款：出现这两个字段说明有人替一条放弃编了责任方。
                    assertFalse(entry.has("category"), "台账码不该带 category（没有归属方）：" + entry);
                    assertFalse(entry.has("clause"), "台账码不该带 clause（没有条款）：" + entry);
                    // 说明走 detail 而不是 zh_hint：zh_hint 是玩家读到那句话的字段，它后面站着第三方口吻闸门。
                    assertFalse(entry.has("zh_hint"), "台账码的说明不许占用 zh_hint：" + entry);
                    assertTrue(entry.hasNonNull("detail"), "台账条目缺 detail：" + entry);
                    assertFalse(entry.path("detail").asText().isBlank(), "detail 是空白：" + entry);
                }
                case "crash" -> {
                    // 崩溃码的形状在四族里是唯一「两个字段都有」的：玩家那句进 zh_hint，
                    // 归因（「我方缺陷 / 模组或我方按首帧分」）进 detail。它不进 category/clause：
                    // CodeLabels 那张表的闸门是第三方口吻的玩家文案，崩溃归因是开发者措辞。
                    for (String field : new String[] {"zh_hint", "detail"}) {
                        assertTrue(entry.hasNonNull(field), "崩溃码缺字段 " + field + "：" + entry);
                        assertFalse(entry.path(field).asText().isBlank(), "字段 " + field + " 是空白：" + entry);
                    }
                    assertFalse(entry.has("category"), "崩溃码不该带 category（归属不在标签表里）：" + entry);
                    assertFalse(entry.has("clause"), "崩溃码不该带 clause：" + entry);
                }
                default -> assertEquals("refusal|gap|ledger|crash", kind, "kind 只有四族：" + entry);
            }
        }
    }

    /**
     * 三族必须能分开筛，且筛出来的东西与三张源表一一对上。
     *
     * <p>没有这一条，{@code kind} 就只是个装饰字段：写错了没人发现，漏掉一族也没人发现。
     * 「同名的码出现在两族里」由 {@code overlap} 显式列出——那种码按标签族导出一次，
     * 名字在 overlap 里查得到，于是「ledger 一族少了谁」是能算出来的，不是靠数字猜的。
     */
    @Test
    void theThreeFamiliesAreSeparatelyFilterable() throws Exception {
        JsonNode root = new ObjectMapper().readTree(Files.readString(REFUSAL_CODES, StandardCharsets.UTF_8));
        Set<String> ledger = new TreeSet<>();
        Set<String> labelled = new TreeSet<>();
        Set<String> kinds = new TreeSet<>();
        Set<String> gaps = new TreeSet<>();
        for (JsonNode entry : root.path("entries")) {
            String kind = entry.path("kind").asText();
            kinds.add(kind);
            if ("ledger".equals(kind)) {
                ledger.add(entry.path("code").asText());
            } else {
                labelled.add(entry.path("code").asText());
            }
            if ("gap".equals(kind)) {
                gaps.add(entry.path("code").asText());
            }
        }
        assertEquals(Set.of("crash", "gap", "ledger", "refusal"), kinds, "四族都必须出现，且不许有第五种 kind");

        Set<String> overlaps = new TreeSet<>();
        for (JsonNode code : root.path("overlap").path("ledgerAlsoLabelled")) {
            overlaps.add(code.asText());
        }
        Set<String> expectedOverlap = new TreeSet<>(LedgerCodes.all());
        expectedOverlap.retainAll(CodeLabels.all());
        assertEquals(expectedOverlap, overlaps, "overlap 必须恰好是「台账码 ∩ 标签码」");

        Set<String> expectedLedger = new TreeSet<>(LedgerCodes.all());
        expectedLedger.removeAll(overlaps);
        assertEquals(expectedLedger, ledger, "kind=ledger 的集合必须等于台账码减去 overlap");

        // kind=gap 说的是「**这一条算我们的缺口**」，不是「这个码声明在缺口枚举里」。
        // `NOT_A_CAPABILITY_GAP` 里那几枚（畸形选择器、未声明的 targets、签名不一致、缺 @Mod 类、
        // 依赖元数据坏）按判据是**模组的事**，导出成 kind=gap 会让按 kind 聚合把模组缺陷算成我方缺口
        // （逻辑审计 D-05）。所以这一栏等于 `all()`，而不是整个枚举。
        // 契约变更：本条期望值随 CLS-016（码表登记面与产物一致）调整，由主导者同批 freezeContract 重算。
        assertEquals(CapabilityGapCodes.all(), gaps,
                "kind=gap 的集合必须等于**缺口集合**（all()），而不是整个枚举：模组侧的码不许算进我方缺口");
        assertTrue(labelled.containsAll(gaps), "缺口码必须同时出现在标签族里: " + gaps);
    }

    private static Set<String> exportedCodes() throws Exception {
        JsonNode root = new ObjectMapper().readTree(Files.readString(REFUSAL_CODES, StandardCharsets.UTF_8));
        Set<String> codes = new LinkedHashSet<>();
        for (JsonNode entry : root.path("entries")) {
            codes.add(entry.path("code").asText());
        }
        return codes;
    }
}
