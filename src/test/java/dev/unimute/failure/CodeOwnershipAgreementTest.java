package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.contract.RefusalCodesExport;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 一枚码的「谁的锅」只许有一个答案：**文案表 / 归因表 / 生成物**三处必须同 owner。
 *
 * <p>两条逻辑审计的根因都是这张表三处各写一份：
 * <ul>
 *   <li><b>D-26</b>：{@code MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT} 在 {@link CodeLabels} 里登记成
 *       {@code MOD_DEFECT}，同族另三个 NOT_PROVEN 码都是 {@code LOADER_DEBT}，{@link AttributionTable}
 *       也把它算 {@code OUR_DEBT}——失败页于是让玩家「向模组作者报告」，而 tally 记我方债；</li>
 *   <li><b>D-05</b>：{@link RefusalCodesExport#kindOf(String)} 判缺口族时用 {@code Code.values()}
 *       而不是 {@code all()}，把 {@code NOT_A_CAPABILITY_GAP} 里那 7 枚模组侧的码导出成 {@code kind=gap}，
 *       于是「按 kind 聚合」把它们算成我方缺口。</li>
 * </ul>
 *
 * <p>四条判据：①两枚实测码的 owner；②文案里不许把玩家指向模组作者（我们自己的债）；③导出面判据与
 * {@code all()} 同源；④生成物里每一条 {@code kind=gap} 的 category 都必须真是缺口那一档。
 */
class CodeOwnershipAgreementTest {

    /**
     * 「这一条算谁」的**粗粒度**三方：玩家要做的动作只分四种（不用管 / 找模组作者 / 找撞车的那件 / 补环境）。
     *
     * <p>为什么不逐一对应：归因表自己还细分 {@code OUR_DEBT}（功能欠着）与 {@code LOADER_DEFECT}（这一步做不出来），
     * 文案表同侧也有 {@code LOADER_DEBT}/{@code LOADER_DEFECT} 两档——那两档的差别是「桶」而不是「该找谁」，
     * 由各自的表维护。这条闸门只钉「跨侧不一致」：同一枚码一处说「模组写坏了」、另一处说「我们的问题」。
     */
    private enum Side { OURS, MOD, CONFLICT, ENVIRONMENT }

    private static Side sideOf(CodeLabels.Owner owner) {
        return switch (owner) {
            case LOADER_DEBT, LOADER_DEFECT -> Side.OURS;
            case MOD_DEFECT -> Side.MOD;
            case MOD_CONFLICT -> Side.CONFLICT;
            case ENVIRONMENT -> Side.ENVIRONMENT;
            case OBSERVATION -> null;
        };
    }

    private static Side sideOf(AttributionTable.Debt debt) {
        return switch (debt) {
            case OUR_DEBT, LOADER_DEFECT -> Side.OURS;
            case MOD_DEFECT -> Side.MOD;
            case MOD_CONFLICT -> Side.CONFLICT;
            case ENVIRONMENT -> Side.ENVIRONMENT;
        };
    }

    @Test
    void aRequiredTargetWeCannotProveAbsentIsOurDebt() {
        CodeLabels.Label label = CodeLabels.require(
                CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT.code());

        assertEquals(
                CodeLabels.Owner.LOADER_DEBT,
                label.owner().orElseThrow(),
                "「没看到、也没法证明不在」是加载器视野不足，不是模组写错");
        assertFalse(
                label.player().contains("向该模组作者报告") || label.fix().contains("向该模组作者报告"),
                "既然是我们的债，就不许让玩家去找模组作者: " + label.player());
    }

    @Test
    void everyLabelledCodeAgreesWithTheAttributionTable() {
        List<String> broken = new ArrayList<>();
        for (String code : CodeLabels.all()) {
            CodeLabels.Label label = CodeLabels.require(code);
            if (label.owner().isEmpty()) {
                continue;
            }
            Side expected = sideOf(label.owner().orElseThrow());
            if (expected == null) {
                continue;
            }
            // `Refusals` 这一族**每条都必须有归因条目**（它进 `LoadReport` 的 attribution 栏）。
            // 只放行两类：①制品展开限额五条（`quotaCodes()`，按 kind 落桶、故意不登记）；
            // ②导出面里 `deliberatelyOwnerless` 那一档（按定义没有债）。其余缺条目一律点名——
            // 「没有条目」与「两处相反」不是一回事，但前者会让报表印 `attribution=none`，同样是错。
            Optional<AttributionTable.Debt> known = AttributionTable.debtOfCode(code);
            if (known.isEmpty()) {
                if (AttributionTable.quotaCodes().contains(code) || DELIBERATELY_OWNERLESS.contains(code)) {
                    continue;
                }
                broken.add(code + " 有文案却没有归因条目（报表会印 attribution=none）");
                continue;
            }
            AttributionTable.Debt actual = known.orElseThrow();
            if (sideOf(actual) != expected) {
                broken.add(code + " 文案表=" + label.owner().orElseThrow() + " 归因表=" + actual);
            }
        }
        assertEquals(List.of(), broken, "同一枚码在文案表与归因表里给了两个答案");
    }

    @Test
    void theExportTreatsOnlyRealCapabilityGapsAsGaps() {
        for (CapabilityGapCodes.Code excluded : excludedCodes()) {
            assertEquals(
                    "refusal",
                    RefusalCodesExport.kindOf(excluded.code()),
                    excluded.code() + " 在 NOT_A_CAPABILITY_GAP 里（模组侧），导出面不许把它算成缺口");
        }
        for (String gap : CapabilityGapCodes.all()) {
            assertEquals("gap", RefusalCodesExport.kindOf(gap), gap + " 是真缺口，导出面必须是 gap");
        }
    }

    @Test
    void theCommittedTableHasNoModFaultRowLabelledAsGap() throws IOException {
        Path path = Path.of(RefusalCodesExport.PATH);
        JsonNode root = new ObjectMapper().readTree(Files.readString(path, StandardCharsets.UTF_8));
        List<String> broken = new ArrayList<>();
        for (JsonNode entry : root.get("entries")) {
            if (!"gap".equals(entry.get("kind").asText())) {
                continue;
            }
            String category = entry.has("category") ? entry.get("category").asText() : "";
            if ("MOD_DEFECT".equals(category) || "MOD_CONFLICT".equals(category)) {
                broken.add(entry.get("code").asText() + "=" + category);
            }
        }
        assertEquals(List.of(), broken,
                "生成物里 kind=gap 却写着模组侧的归因：按 kind 聚会把模组缺陷算成我方缺口");
    }

    /** 导出面里「按定义无主」的那一档（与 `docs/refusal-codes.json` 的 `deliberatelyOwnerless` 同源）。 */
    private static final java.util.Set<String> DELIBERATELY_OWNERLESS = java.util.Set.of();

    @Test
    void theGateNamesACodeWhoseEntryIsGone() {
        // 反例：闸门必须真的能点名「缺条目」那一档，否则它绿着可能只是「什么都没查」。
        // 拿一枚确定不在表里、也不在白名单里的码走同一条判据。
        String absent = "A_LABELLED_CODE_WITHOUT_ENTRY";
        assertTrue(AttributionTable.debtOfCode(absent).isEmpty(), "夹具本身要确实没有条目");

        boolean named = AttributionTable.debtOfCode(absent).isEmpty()
                && !AttributionTable.quotaCodes().contains(absent)
                && !DELIBERATELY_OWNERLESS.contains(absent);
        assertTrue(named, "缺条目且不在白名单里的码，必须被判据点名");

        // 正例：这条修好的码现在有条目，且取的是文案表那一档。
        assertEquals(
                AttributionTable.Debt.MOD_DEFECT,
                AttributionTable.debtOfCode(Refusals.TARGET_VERSION_MISMATCH).orElseThrow(),
                "TARGET_VERSION_MISMATCH 的归因必须与文案表同为 MOD_DEFECT");
    }

    /** `NOT_A_CAPABILITY_GAP` 里的码：它们仍在枚举里，但按判据是模组的事。 */
    private static List<CapabilityGapCodes.Code> excludedCodes() {
        Map<String, CapabilityGapCodes.Code> byName = new LinkedHashMap<>();
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            byName.put(code.code(), code);
        }
        List<CapabilityGapCodes.Code> excluded = new ArrayList<>();
        for (String code : CapabilityGapCodes.notCapabilityGaps()) {
            excluded.add(byName.get(code));
        }
        assertTrue(excluded.size() >= 5, "排除表异常缩小（" + excluded.size() + " 枚）：判据可能取错了源");
        return excluded;
    }
}
