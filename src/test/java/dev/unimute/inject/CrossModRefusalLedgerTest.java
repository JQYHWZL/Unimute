package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 跨模组冲突的台账：<b>一条声称一行</b>，不随撞车对数增长。
 *
 * <h2>这一条钉的原错</h2>
 *
 * <p>{@code report.refusedClaims()} 是「谁该被拒」的唯一权威（按碰撞落点去重后回答）。
 * 引擎曾经自己抄了一份判定：外层遍历 collisions、内层遍历 claims，落点键相等就记一行 REFUSED。
 * {@code CrossModPatch.decide} 现在每个落点只产出一条代表作，所以标准路径上看不出问题；
 * 但 {@link CrossModPatch.Report} 是公开构造器，不约束「一个落点至多一条 collision」——
 * 一旦同一落点传进多条，同一 claim 就会按对数被重复记成多行，台账里出现同一 mixin 改同一成员的
 * 「两次拒绝」，读的人会以为它被拒了两个不同的落点。
 *
 * <p>所以这里刻意用<b>违反 decide 常规输出</b>的三条同落点 collision 造出旧实现的放大条件，
 * 断言：REFUSED 行数 = 被拒声称数（3），每一条声称恰好一行，且该落点的多条见证都落在 detail 里不丢。
 */
class CrossModRefusalLedgerTest {

    private static final String HOST = "com.example.owner.Widget";
    private static final String OWNER = "owner";

    private static CrossModPatch.Facts facts() {
        return new CrossModPatch.Facts(
                Map.of(HOST, OWNER),
                Map.of(
                        "com.example.a.FirstMixin", "first",
                        "com.example.b.SecondMixin", "second",
                        "com.example.c.ThirdMixin", "third"),
                Map.of("first", "First Mod", "second", "Second Mod", "third", "Third Mod"));
    }

    private static CrossModPatch.Landing landing() {
        return new CrossModPatch.Landing(HOST, "tick", "()V");
    }

    private static CrossModPatch.Claim claim(String mixinClass, String modId) {
        return new CrossModPatch.Claim(landing(), mixinClass, modId, "", "Inject", InjectionKind.INJECT.name(),
                "@Inject(method=\"tick()V\")");
    }

    /** 三家同落点：三条两两碰撞，全部指向同一个 landing key。 */
    private static CrossModPatch.Report reportWithThreePairCollisionsOnOneLanding() {
        CrossModPatch.Landing site = landing();
        CrossModPatch.Claim a = claim("com.example.a.FirstMixin", "first");
        CrossModPatch.Claim b = claim("com.example.b.SecondMixin", "second");
        CrossModPatch.Claim c = claim("com.example.c.ThirdMixin", "third");
        List<CrossModPatch.Collision> collisions = List.of(
                new CrossModPatch.Collision(site, a, b, OWNER),
                new CrossModPatch.Collision(site, a, c, OWNER),
                new CrossModPatch.Collision(site, b, c, OWNER));
        return new CrossModPatch.Report(
                List.of(a, b, c),
                List.of(new CrossModPatch.Verdict(CrossModPatch.Rule.R3_COLLISION, site, List.of(a, b, c))),
                collisions, List.of(), List.of(), 1, 0, 0, facts());
    }

    private static InjectionEngine.Outcome refuse(CrossModPatch.Report report) throws Exception {
        Method method = InjectionEngine.class.getDeclaredMethod(
                "crossModRefusal", CrossModPatch.Report.class, List.class, List.class);
        method.setAccessible(true);
        return (InjectionEngine.Outcome) method.invoke(null, report, List.of(), new ArrayList<String>());
    }

    @Test
    void oneRefusedClaimProducesExactlyOneLedgerRow() throws Exception {
        CrossModPatch.Report report = reportWithThreePairCollisionsOnOneLanding();
        assertEquals(3, report.collisions().size(), "夹具：三条两两碰撞指向同一落点");
        assertEquals(3, report.refusedClaims().size(), "被拒的声称是三条，不是「碰撞对数」六条");

        List<InjectionEngine.LedgerEntry> refused = refuse(report).ledger().stream()
                .filter(entry -> entry.status() == InjectionEngine.Status.REFUSED)
                .toList();

        assertEquals(3, refused.size(),
                "REFUSED 行数必须等于被拒声称数：按碰撞对数重复记账会让同一 mixin 出现多行。实际=" + refused);
        assertEquals(3, refused.stream().map(InjectionEngine.LedgerEntry::mixinClass).distinct().count(),
                "同一个 mixin 在同一落点只许出现一次：" + refused);
        assertTrue(refused.stream().allMatch(
                        entry -> entry.code().equals(dev.unimute.failure.Refusals.CROSS_MOD_PATCH_COLLISION)),
                "每一行都要带同一个拒绝码：" + refused);
    }

    @Test
    void everyWitnessOfTheLandingStaysInTheDetail() throws Exception {
        CrossModPatch.Report report = reportWithThreePairCollisionsOnOneLanding();
        List<InjectionEngine.LedgerEntry> refused = refuse(report).ledger().stream()
                .filter(entry -> entry.status() == InjectionEngine.Status.REFUSED)
                .toList();

        assertFalse(refused.isEmpty(), "被拒落点上必须有台账行");
        for (InjectionEngine.LedgerEntry entry : refused) {
            String detail = entry.detail();
            assertTrue(detail.contains("落点=" + HOST + "#tick()V"), "见证要给出解析后的落点：" + detail);
            assertTrue(detail.contains("FirstMixin") && detail.contains("SecondMixin")
                            && detail.contains("ThirdMixin"),
                    "同一落点的三条见证都要留在 detail 里，行数去重不等于证据减少：" + detail);
        }
    }

    @Test
    void noByteIsWrittenWhenTheWholeLoadingBandIsRefused() throws Exception {
        InjectionEngine.Outcome outcome = refuse(reportWithThreePairCollisionsOnOneLanding());

        assertTrue(outcome.transformedClasses().isEmpty(), "整带拒绝时一条字节都不许写");
        assertTrue(outcome.crossModRefusal().isPresent(), "拒绝事实要交回装配层，不能只留在台账里");
        assertTrue(outcome.ledger().stream().noneMatch(entry -> entry.status() == InjectionEngine.Status.APPLIED),
                "零 APPLIED 是这条路径的定义，不是事后撤回的结果");
    }
}
