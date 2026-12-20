package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 依赖判定的硬规矩：依赖环<b>留痕不拒</b>、{@code provides} 冒充拒绝、以及「读不懂范围就说读不懂」。
 *
 * <p>2026-12-20 的口径修正（主导者依据上游源码对照）：依赖强弱<b>不进拓扑</b>——Fabric 没有全序
 * （入口点按发现顺序执行），FML 只把显式 {@code before}/{@code after} 当边。于是「互相必需」不是
 * 「谁先装没有解」，而是作者写了互指；集合里一件不缺时两侧都能加载，判死是误杀。
 * 真正的顺序环（显式 ordering 成环）仍然致命，由 {@link OrderingGraph} 判（见 {@code OrderingGraphTest}）。
 *
 * <p>冒充与「读不懂范围」两条不变：放行会让两套同名内容同时注册，或者让不确定的版本被判成满足。
 */
class DependencyGuardTest {

    /**
     * 自依赖：留痕，不拒。
     *
     * <p>改前：判 {@code DEPENDENCY_CYCLE}/{@code MOD_DEFECT} 整件拒绝。改后：判决是 {@code Accepted}
     * （它自己就在集合里，依赖是满足的），另有一条 {@code CycleNote} 说明「这条声明是作者写错了」。
     * 这条翻转不是放宽判据，而是把「依赖边」与「拓扑边」分开——旧判据把两张图合成了一张。
     */
    @Test
    void selfDependencyIsNotedInsteadOfRefused() {
        UmIr.Mod mod = mod("selfish", "1.0.0", dep("selfish", UmIr.DependencyKind.REQUIRED, "[1.0.0,)"));

        DependencyGraph.Verdict verdict = DependencyGraph.evaluate(List.of(mod));

        assertInstanceOf(DependencyGraph.Verdict.Accepted.class, verdict,
                () -> "自依赖不该挡住装载：它自己就在集合里，缺的不是件而是作者写错了一行");
        DependencyGraph.Outcome outcome = DependencyGraph.resolve(
                List.of(mod), DependencySources.loadedOnly(List.of(mod)));
        assertEquals(1, outcome.notes().size(), () -> "环必须留痕，不许静默消失: " + outcome.notes());
        assertEquals(DependencyGraph.CODE_DEPENDENCY_CYCLE, outcome.notes().get(0).code());
        assertTrue(outcome.notes().get(0).detail().contains("selfish"), outcome.notes().get(0).detail());
        assertTrue(outcome.notes().get(0).detail().contains("作者写错"), outcome.notes().get(0).detail());
    }

    /** 互指的两件：留痕不拒，理由要写出「环上没有谁缺件」，让读的人知道这不是缺件。 */
    @Test
    void twoModDependencyCycleIsNotedWithTheWholeCycle() {
        UmIr.Mod left = mod("alpha", "1.0.0", dep("beta", UmIr.DependencyKind.REQUIRED, "[1.0.0,)"));
        UmIr.Mod right = mod("beta", "1.0.0", dep("alpha", UmIr.DependencyKind.REQUIRED, "[1.0.0,)"));

        DependencyGraph.Outcome outcome =
                DependencyGraph.resolve(List.of(left, right), DependencySources.loadedOnly(List.of(left, right)));

        assertInstanceOf(DependencyGraph.Verdict.Accepted.class, outcome.verdict(),
                () -> "两件都在集合里，互相必需不等于装不上：" + outcome.verdict());
        assertEquals(1, outcome.notes().size(), () -> "环必须留痕: " + outcome.notes());
        String detail = outcome.notes().get(0).detail();
        assertTrue(detail.contains("alpha") && detail.contains("beta") && detail.contains("→"), detail);
        assertTrue(detail.contains("不进拓扑"), detail);
    }

    @Test
    void providesThatShadowsAnotherModsRealIdIsRefused() {
        UmIr.Mod owner = mod("realmod", "2.0.0");
        UmIr.Mod faker = mod("faker", "1.0.0");

        LoadRefusal refusal = firstRefusal(
                DependencyGraph.evaluate(List.of(owner, faker), DependencyGraph.platformProvidedIds(),
                        Map.of("realmod", "faker")));

        assertEquals(DependencyGraph.CODE_PROVIDES_IMPERSONATES, refusal.code());
        assertTrue(refusal.detail().contains("faker"), refusal.detail());
        assertTrue(refusal.detail().contains("realmod"), refusal.detail());
    }

    @Test
    void providesForAnIdNobodyElseOwnsIsRecordedAsTheProvider() {
        UmIr.Mod provider = mod("provider", "1.0.0");

        DependencyGraph.Verdict verdict = DependencyGraph.evaluate(
                List.of(provider), DependencyGraph.platformProvidedIds(), Map.of("api-shim", "provider"));

        DependencyGraph.Verdict.Accepted accepted =
                assertInstanceOf(DependencyGraph.Verdict.Accepted.class, verdict);
        assertEquals("provider", accepted.providedBy().get("api-shim"));
    }

    @Test
    void rangeWeCannotParseSaysSoInsteadOfCountingAsSatisfied() {
        UmIr.Mod dependent = mod("dependent", "1.0.0", dep("target", UmIr.DependencyKind.REQUIRED, "@1.0.5"));
        UmIr.Mod target = mod("target", "1.0.5");

        LoadRefusal refusal = firstRefusal(DependencyGraph.evaluate(List.of(dependent, target)));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_RANGE_UNPARSEABLE, refusal.code());
        assertTrue(refusal.detail().contains("无法判断") || refusal.detail().contains("无法解析"), refusal.detail());
        assertTrue(refusal.detail().contains("@1.0.5"), refusal.detail());
    }

    private static LoadRefusal firstRefusal(DependencyGraph.Verdict verdict) {
        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict);
        assertEquals(1, refused.refusals().size(), () -> "只该有一条拒绝: " + refused.refusals());
        return refused.refusals().get(0);
    }

    private static UmIr.Dependency dep(String modId, UmIr.DependencyKind kind, String range) {
        return new UmIr.Dependency(
                modId, kind, range, new UmIr.Origin("fabric", "fabric.mod.json", "/depends/" + modId));
    }

    private static UmIr.Mod mod(String id, String version, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 1L),
                new UmIr.Identity(id, version, id, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }
}
