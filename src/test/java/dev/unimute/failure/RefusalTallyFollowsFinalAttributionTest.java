package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 判决行与分桶必须说同一件事：**被降级成加载器缺陷的记录，不许在 tally 里仍然记成模组缺陷。**
 *
 * <h2>这条闸门钉的是哪一次矛盾</h2>
 *
 * <p>{@link UpstreamGate} 判定「这个模组缺陷拿不出上游对照」时，走 {@code downgrade}：**原码与原条款不动**，
 * 只把 attribution 换成 {@link Attribution.LoaderInternal}，并在 detail 末尾写「原判 …／MOD_DEFECT」。
 * 而 {@link RefusalTally} 当时**先查归因表**（{@code AttributionTable.tryOf(code)}）：那一张表回答的是
 * 「这个码默认算谁的」，于是 {@code MIXIN_REQUIRE_COUNT_UNMET}、{@code ENTRYPOINT_CONSTRUCTOR_ABSENT}
 * 与那批元数据码降级之后照样进 {@code MOD_DEFECT=}，而同一份判决行的 detail 说「按规则改记加载器缺陷」。
 * 玩家/复核者读到的两份产物对同一条给出相反归属——这是归因面上最贵的一种错。
 *
 * <p>判据：分桶以**最终归属**（{@link LoadRefusal#kind()}）为准，归因表只在「加载器缺陷」这一档做细化
 * （区分「我们没做」与「我们做错」），不再拥有否决权。
 */
class RefusalTallyFollowsFinalAttributionTest {

    /** 一条「码的默认归属是模组缺陷、但已被降级成加载器缺陷」的记录：tally 必须记加载器侧。 */
    @Test
    void aDowngradedModDefectLandsInTheLoaderBucket() {
        String code = Refusals.MIXIN_REQUIRE_COUNT_UNMET;
        assertEquals(AttributionTable.Debt.MOD_DEFECT, AttributionTable.tryOf(code).orElseThrow(),
                "这条用例的前提：该码在归因表里的默认归属是模组缺陷（否则它钉不住那次矛盾）");

        LoadRefusal downgraded = new LoadRefusal(code, "example:mod.jar#inject", "CLS-005",
                "原判 " + code + "／MOD_DEFECT，按规则改记加载器缺陷（拿不出上游对照）",
                new Attribution.LoaderInternal("upstream-gate", "模组缺陷必须有上游对照", true), true);

        RefusalTally tally = RefusalTally.of(List.of(downgraded));
        assertEquals(0, tally.count(RefusalTally.Bucket.MOD_DEFECT),
                "降级之后不许再进模组缺陷桶：" + String.valueOf(tally.byBucket()));
        assertEquals(1, tally.count(RefusalTally.Bucket.LOADER_DEFECT),
                "降级之后必须进加载器缺陷桶：" + String.valueOf(tally.byBucket()));
        assertEquals(1, tally.total(), "一条记录只许落一个桶");
        assertTrue(downgraded.detail().contains("改记加载器缺陷"), downgraded.detail());
    }

    /** 反向：最终归属仍是模组缺陷时照旧进那一桶（这条判据不是「一律不记模组」）。 */
    @Test
    void anUndowngradedModDefectStillLandsInTheModBucket() {
        String code = Refusals.MIXIN_REQUIRE_COUNT_UNMET;
        LoadRefusal refusal = new LoadRefusal(code, "example:mod.jar#inject", "CLS-005",
                "注入点计数要求没满足，且这条码的归因是模组缺陷",
                new Attribution.SingleModArtifact("example", "注入点必须命中声明的数量",
                        List.of("mixin.json:12")), false);

        RefusalTally tally = RefusalTally.of(List.of(refusal));
        assertEquals(1, tally.count(RefusalTally.Bucket.MOD_DEFECT), String.valueOf(tally.byBucket()));
        assertEquals(0, tally.count(RefusalTally.Bucket.LOADER_DEFECT), String.valueOf(tally.byBucket()));
    }
}
