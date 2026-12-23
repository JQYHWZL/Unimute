package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.LandingArbitration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * 两阶段落点裁定：第一趟只为问玩家、其产物整体丢弃；第二趟用存活集合重跑。
 *
 * <p><b>这条用例在证什么</b>（审② E1）：此前两趟共用同一个 {@code first} 变量——第二趟的结果写回
 * 「第一趟」那一格，读代码的人分不清此刻手里是丢弃的探索结果还是最终落地结果。{@code twoPhase} 把
 * {@code exploration} 与 {@code settled} 拆成两个不同的事实，这里逐条钉住四件事：
 *
 * <ol>
 *   <li>第一趟不干净且可继续 ⇒ 返回**第二趟**的结果（不是探索结果）；</li>
 *   <li>第一趟干净 ⇒ 它就是结果，**不回滚、不重跑**（别为了「拆开」多跑一趟、把计数算两遍）；</li>
 *   <li>第一趟被丢弃 ⇒ 回滚**恰好一次**（{@code exploration} 的 static 计数不许留到第二趟）；</li>
 *   <li>裁决阻断 ⇒ 交回带码拒绝，**第二趟一次都不跑**。</li>
 * </ol>
 *
 * <p>反例只改一个变量（{@code landing().clean()} 的真假 / {@code resolve} 是否阻断），所以它拦得住
 * 「把第二趟结果写回第一趟」「忘了回滚」「阻断后还去跑第二趟」这三种回退，不会因为夹具恰好长一样而假绿。
 */
class InjectionWiringTwoPhaseTest {

    @Test
    void aDiscardedExplorationPassIsReplacedByTheSettledPass() throws Exception {
        AtomicInteger rollbacks = new AtomicInteger();
        AtomicInteger resolves = new AtomicInteger();
        AtomicInteger settledRuns = new AtomicInteger();

        InjectionWiring.Applied batch = InjectionWiring.twoPhase(
                () -> pass("EXPLORATION", dirty()),
                rollbacks::incrementAndGet,
                landing -> {
                    resolves.incrementAndGet();
                    return new LandingChoiceGate.Resolved(
                            Map.of("fp", "bench.FirstMixin#a()V"), List.of("landing-choice asked"), Optional.empty(), "");
                },
                choices -> {
                    settledRuns.incrementAndGet();
                    return pass("SETTLED", clean());
                });

        assertTrue(batch.ledgerLines().contains("SETTLED"),
                "两趟拆开后返回的必须是第二趟（存活集合重跑）的结果，不是第一趟的探索结果: " + batch.ledgerLines());
        assertFalse(batch.ledgerLines().contains("EXPLORATION"),
                "第一趟的字节与记录表整体丢弃，不许残留在最终结果里: " + batch.ledgerLines());
        assertTrue(batch.ledgerLines().contains("landing-choice asked"),
                "第二趟结果要带上玩家面留痕（withLeadingLines）: " + batch.ledgerLines());
        assertEquals(1, rollbacks.get(), "第一趟产物被丢弃时必须回滚它恰好一次");
        assertEquals(1, resolves.get(), "问玩家恰好一次");
        assertEquals(1, settledRuns.get(), "第二趟恰好跑一次");
    }

    @Test
    void aCleanExplorationIsReturnedWithoutRollingBackOrRerunning() throws Exception {
        AtomicInteger rollbacks = new AtomicInteger();
        AtomicInteger settledRuns = new AtomicInteger();

        InjectionWiring.Applied batch = InjectionWiring.twoPhase(
                () -> pass("EXPLORATION", clean()),
                rollbacks::incrementAndGet,
                landing -> {
                    throw new AssertionError("第一趟干净时不该问玩家");
                },
                choices -> {
                    settledRuns.incrementAndGet();
                    return pass("SETTLED", clean());
                });

        assertTrue(batch.ledgerLines().contains("EXPLORATION"),
                "第一趟就干净时它就是最终结果，不许被替换: " + batch.ledgerLines());
        assertEquals(0, rollbacks.get(), "没有丢弃任何一趟，就不许回滚（否则会把合法计数抹掉）");
        assertEquals(0, settledRuns.get(), "第一趟干净时不该重跑第二趟");
    }

    @Test
    void aBlockedResolutionRefusesWithoutRunningTheSettledPass() throws Exception {
        AtomicInteger rollbacks = new AtomicInteger();
        AtomicInteger settledRuns = new AtomicInteger();

        InjectionWiring.Applied batch = InjectionWiring.twoPhase(
                () -> pass("EXPLORATION", dirty()),
                rollbacks::incrementAndGet,
                landing -> new LandingChoiceGate.Resolved(
                        Map.of(), List.of(), Optional.of("LAUNCH_CHOICE_UNAVAILABLE"), "没有可用的选择界面"),
                choices -> {
                    settledRuns.incrementAndGet();
                    return pass("SETTLED", clean());
                });

        assertTrue(batch.refusal().isPresent(),
                "裁决阻断时必须交回带码拒绝，供 runHost 产判决行: " + batch.refusal());
        assertEquals(1, rollbacks.get(), "阻断前第一趟产物同样被丢弃，回滚必须发生");
        assertEquals(0, settledRuns.get(), "阻断后第二趟一次都不许跑——那是凭空的字节改写");
        assertTrue(batch.ledgerLines().contains("EXPLORATION"),
                "阻断时带回的是第一趟结果的拒绝事实（其字节随后整体丢弃）: " + batch.ledgerLines());
    }

    /**
     * ⑮：拒绝出口同样要把装配期记的缺口并进来。此前只有正常出口合并 {@code batch.gaps()+gaps}，拒绝出口
     * 直接返回、绕过了合并，于是「插件不可用 / 字节缺席 / 部分目标被否」在拒绝时全丢——而拒绝恰恰是最需要
     * 让读者看见「我们没做」的时刻。现在 {@code mergeGaps} 是唯一出口的一份实现，这里钉住它不丢拒绝事实也不丢缺口。
     */
    @Test
    void aRefusedBatchStillCarriesTheGapsRecordedBeforeTheDecision() {
        InjectionWiring.Applied refused =
                pass("EXPLORATION", dirty()).withRefusal("MIXIN_SLOT_EXCLUSIVE_CONFLICT", "两件制品撞同一插槽");
        HostRunner.Gap outer = new HostRunner.Gap(
                "MIXIN_PLUGIN_UNRESOLVED", "probemod", "插件类取不到；这一条必须在拒绝时也出现");

        InjectionWiring.Applied merged = InjectionWiring.mergeGaps(refused, List.of(outer));

        assertTrue(merged.refusal().isPresent(), "并缺口时不许把拒绝事实丢掉");
        assertTrue(merged.gaps().contains(outer), "拒绝时前面记的缺口必须并进最终结果（拒绝时最需要它）");
    }

    // ------------------------------------------------------------------ 夹具

    private static InjectionWiring.Applied pass(String marker, LandingArbitration.Analysis landing) {
        return new InjectionWiring.Applied(
                Map.of(),
                List.of(marker),
                List.of(),
                List.of(),
                List.of(),
                0,
                0,
                0,
                0,
                List.of(),
                new InjectionWiring.HookStatus(false, "test"),
                landing,
                List.of(),
                Optional.empty());
    }

    private static LandingArbitration.Analysis clean() {
        return new LandingArbitration.Analysis(List.of(), List.of(), Map.of());
    }

    private static LandingArbitration.Analysis dirty() {
        LandingArbitration.Conflict conflict = new LandingArbitration.Conflict(
                "fp",
                "bench.Host#run()V|INVOKE|Lbench/Sink;mix()V|整方法|ordinal=any|shift=NONE|by=0|opcode=any",
                new LandingArbitration.Side("bench.FirstMixin", "a()V", "aaaa"),
                new LandingArbitration.Side("bench.SecondMixin", "b()V", "bbbb"),
                "归一化后第 2 条指令不同");
        return new LandingArbitration.Analysis(List.of(conflict), List.of(), Map.of());
    }
}
