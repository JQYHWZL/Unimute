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

    @Test
    void everyExportedCodeResolvesInTheTable() throws Exception {
        Set<String> extra = new TreeSet<>();
        for (String code : exportedCodes()) {
            // 台账族的来源是 LedgerCodes，本来就不在 CodeLabels 里；它们由 kind=ledger 那条判据核。
            if (LedgerCodes.isLedgerCode(code)) {
                continue;
            }
            if (CodeLabels.of(code).isEmpty()) {
                extra.add(code);
            }
        }
        assertTrue(extra.isEmpty(), "refusal-codes.json 里这些码在 CodeLabels 里不存在（手写词条？）：" + extra);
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
                    for (String field : new String[] {"category", "clause", "zh_hint"}) {
                        assertTrue(entry.hasNonNull(field), kind + " 条目缺字段 " + field + "：" + entry);
                        assertFalse(entry.path(field).asText().isBlank(), "字段 " + field + " 是空白：" + entry);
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
                default -> assertEquals("refusal|gap|ledger", kind, "kind 只有三族：" + entry);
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

        Set<String> expectedGap = new TreeSet<>();
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            expectedGap.add(code.code());
        }
        assertEquals(expectedGap, gaps, "kind=gap 的集合必须等于 CapabilityGapCodes 的登记");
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
