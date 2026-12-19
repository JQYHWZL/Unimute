package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.HostCodes;
import dev.unimute.failure.LedgerCodes;
import dev.unimute.failure.Refusals;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * 码表导出面的人口普查：**四族都得在，一条都不许丢，四族之外的名字仍然炸**。
 *
 * <h2>它补的那个洞</h2>
 *
 * <p>导出器此前只遍历 {@link CodeLabels} 与 {@link LedgerCodes} 两张表，并且「遇到不是拒绝码的名字就抛」。
 * 而 {@code CodeLabels} 里同时坐着崩溃码（{@link HostCodes}）——于是整份产物**在 main 上根本生成不出来**：
 *
 * <pre>
 * IllegalStateException: 码表里出现了不属于拒绝码的名字：GAME_MAIN_THREW
 *   at RefusalCodesExport.requireRefusalCode(RefusalCodesExport.java:74)
 * </pre>
 *
 * <p>判据错在「导出面 = 拒绝码」这个前提：这份 JSON 是**导出面**，不是只许放拒绝码的仓库。
 * 现在四族各按自己的来源导出：{@code refusal}（{@link Refusals}）、{@code gap}
 * （{@link CapabilityGapCodes}）、{@code crash}（{@link HostCodes}）、{@code ledger}（{@link LedgerCodes}）。
 *
 * <h2>三条判据，两个方向</h2>
 *
 * <ol>
 *   <li>四族各至少有一条按正确的 {@code kind} 导出——只有三族时这条会红（原来就是这样丢的）；</li>
 *   <li>导出条数**等于四族并集的条数**——一个码只导出一条，谁都不许因为「它同时属于两族」而消失；</li>
 *   <li>四族之外的名字仍然抛——这是真错（有人在表外造了词），不许因为放宽了前一条一起放过。</li>
 * </ol>
 */
class RefusalCodesExportKindsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 四族各取一条代表，逐个断言 kind：拿一个真实的码，不构造假名字。 */
    @Test
    void eachOfTheFourFamiliesIsExportedWithItsOwnKind() throws Exception {
        JsonNode entries = entries();
        assertKind(entries, Refusals.MOD_METADATA_MISSING, "refusal");
        assertKind(entries, CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code(), "gap");
        assertKind(entries, HostCodes.GAME_MAIN_THREW, "crash");
        assertKind(entries, LedgerCodes.TARGET_MEMBER_UNRESOLVED, "ledger");
    }

    @Test
    void theExportCoversTheUnionOfTheFourTablesExactly() throws Exception {
        Set<String> union = new TreeSet<>();
        union.addAll(Refusals.declaredCodes());
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            union.add(code.code());
        }
        union.addAll(HostCodes.all());
        union.addAll(LedgerCodes.all());
        // 标签表里那几条「不在上面四张表、但已经写了玩家文案」的引导链码也在这个导出面上。
        union.addAll(CodeLabels.all());

        Set<String> exported = new TreeSet<>();
        for (JsonNode entry : entries()) {
            exported.add(entry.path("code").asText());
        }
        assertEquals(union, exported, "导出面必须正好是四族的并集：少了谁、多了谁都在这里看见");
        assertEquals(union.size(), entries().size(), "一个码只许一条记录（两条会让按 kind 筛的集合各多一件）");
    }

    @Test
    void aNameOutsideAllFourFamiliesStillThrows() {
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> RefusalCodesExport.kindOf("NOT_A_CODE_ANYWHERE_9F3"),
                "四族之外的名字必须炸：这是「有人在表外造词」，放宽导出面不等于放宽这条");
        assertTrue(refused.getMessage().contains("NOT_A_CODE_ANYWHERE_9F3"), "失败行要点名是哪个名字");
    }

    @Test
    void theKindOfEveryLabelledCodeIsOneOfTheFour() {
        for (String code : CodeLabels.all()) {
            String kind = RefusalCodesExport.kindOf(code);
            assertTrue(Set.of("refusal", "gap", "crash", "ledger").contains(kind),
                    "标签表里的码只能落进四族之一，实际 " + code + " -> " + kind);
        }
    }

    /** 每条记录的字段与它的 kind 对得上：台账码没有归属方/条款，崩溃码两个字段都有。 */
    @Test
    void fieldsFollowTheirFamily() throws Exception {
        for (JsonNode entry : entries()) {
            String kind = entry.path("kind").asText();
            String code = entry.path("code").asText();
            switch (kind) {
                case "refusal", "gap" -> {
                    assertTrue(entry.hasNonNull("zh_hint"), kind + " 族的 " + code + " 缺 zh_hint");
                    // category 与 clause 都不强制：有的码按定义算不出归属（标签里写的是 Optional.empty()），
                    // 有的码条款由别处承载。要求这两列必须有值，会把它们逼成编一个归属或条款号。
                }
                case "crash" -> {
                    assertTrue(entry.hasNonNull("zh_hint"), "崩溃码的 " + code + " 缺玩家文案");
                    assertTrue(entry.hasNonNull("detail"), "崩溃码的 " + code + " 缺归因");
                }
                case "ledger" -> {
                    assertTrue(entry.hasNonNull("detail"), "台账码的 " + code + " 缺 detail");
                    assertTrue(!entry.has("clause") || entry.path("clause").isNull(),
                            "台账码不该有条款：" + code);
                }
                default -> throw new AssertionError("出现了第四种以外的 kind：" + kind + " @ " + code);
            }
        }
    }

    // ---------------------------------------------------------------- 判据本体

    private static JsonNode entries() throws Exception {
        String json = RefusalCodesExport.json();
        JsonNode root = MAPPER.readTree(json);
        assertTrue(root.path("entries").size() > 0, "导出结果一条都没有：判据会退化成永远通过");
        return root.path("entries");
    }

    private static void assertKind(JsonNode entries, String code, String expected) {
        Set<String> kinds = new LinkedHashSet<>();
        for (JsonNode entry : entries) {
            if (code.equals(entry.path("code").asText())) {
                kinds.add(entry.path("kind").asText());
            }
        }
        assertEquals(Set.of(expected), kinds, code + " 应当只以 kind=" + expected + " 出现一次");
    }
}
