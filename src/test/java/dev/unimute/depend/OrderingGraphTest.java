package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 顺序图：显式 {@code ordering} 边成环才致命；依赖环没有顺序边时不致命。
 *
 * <p>这一条钉的是「两张图被合成了一张」那个缺陷。改前的形态：必需依赖边既判缺件、又当拓扑边，
 * 于是 A 必需 B、B 必需 A 被判成致命环并整批拒绝——而两件都在集合里，缺的件一件都没有。
 * 改后的形态：依赖图只管缺件与冲突，环只留痕；顺序图（本类）只看显式 before/after，环在这里致命。
 *
 * <p>依据（写进判据，不是口头理由）：Fabric 没有全序拓扑（入口点按发现顺序执行）；FML 的
 * {@code ModSorter.addDependency} 只按 {@code ordering} 加边，{@code None} 不加。
 */
class OrderingGraphTest {

    /** 依赖环、无顺序边：不致命（依赖图给 Accepted + 一条留痕）。 */
    @Test
    void aDependencyCycleWithoutOrderingEdgesIsNotFatal() {
        UmIr.Mod left = mod("alpha", dep("beta", "1.0.0", null));
        UmIr.Mod right = mod("beta", dep("alpha", "1.0.0", null));

        DependencyGraph.Outcome outcome =
                DependencyGraph.resolve(List.of(left, right), DependencySources.loadedOnly(List.of(left, right)));

        assertInstanceOf(DependencyGraph.Verdict.Accepted.class, outcome.verdict(),
                () -> "没有顺序边就没有「谁先装」的矛盾：" + outcome.verdict());
        assertEquals(List.of(), OrderingGraph.refusals(List.of(left, right)), "没有 ordering 边，顺序图不该有结论");
        assertEquals(1, outcome.notes().size(), () -> "但环必须留痕: " + outcome.notes());
    }

    /** 顺序边成环：致命，且拒绝行要写出完整的边序列与「这不是依赖环」。 */
    @Test
    void orderingEdgesThatFormACycleAreFatal() {
        UmIr.Mod left = mod("alpha", dep("beta", "1.0.0", "AFTER"));
        UmIr.Mod right = mod("beta", dep("alpha", "1.0.0", "AFTER"));

        List<LoadRefusal> refusals = OrderingGraph.refusals(List.of(left, right));

        assertEquals(1, refusals.size(), () -> "顺序环必须拒绝: " + refusals);
        LoadRefusal refusal = refusals.get(0);
        assertEquals(OrderingGraph.CODE_ORDERING_CYCLE, refusal.code());
        assertEquals(FailureKind.MOD_DEFECT, refusal.kind(), "作者把两条 ordering 写成互指，是制品的事");
        assertTrue(refusal.detail().contains("alpha") && refusal.detail().contains("beta"), refusal.detail());
        assertTrue(refusal.detail().contains("→"), refusal.detail());
        assertTrue(refusal.detail().contains("不是依赖环"), "两条环的结论不同，拒绝行必须说清是哪一种: " + refusal.detail());
    }

    /** 单向的 AFTER 不构成环：顺序图的判据是「成环」而不是「有边」。 */
    @Test
    void aSingleDirectionalEdgeIsNotACycle() {
        UmIr.Mod late = mod("late", dep("early", "1.0.0", "AFTER"));
        UmIr.Mod early = mod("early");

        assertEquals(List.of(), OrderingGraph.refusals(List.of(late, early)));
        assertEquals(1, OrderingGraph.edgesOf(List.of(late, early)).size(), "AFTER 是一条边");
        assertEquals("late", OrderingGraph.edgesOf(List.of(late, early)).get(0).fromModId());
        assertEquals("early", OrderingGraph.edgesOf(List.of(late, early)).get(0).toModId());
    }

    /** 两边都写 {@code BEFORE}：各自都要在对方之前，互指，成环。 */
    @Test
    void twoBeforeEdgesPointingAtEachOtherAreACycle() {
        UmIr.Mod left = mod("alpha", dep("beta", "1.0.0", "BEFORE"));
        UmIr.Mod right = mod("beta", dep("alpha", "1.0.0", "BEFORE"));

        assertEquals(1, OrderingGraph.refusals(List.of(left, right)).size(),
                "两边都要在前 = 互指，顺序无解");
    }

    /** 一边 {@code BEFORE}、另一边 {@code AFTER} 说的是同一件事（先 alpha 后 beta），不是环。 */
    @Test
    void aBeforeOnOneSideAndAfterOnTheOtherDescribeTheSameOrder() {
        UmIr.Mod left = mod("alpha", dep("beta", "1.0.0", "BEFORE"));
        UmIr.Mod right = mod("beta", dep("alpha", "1.0.0", "AFTER"));

        assertEquals(List.of(), OrderingGraph.refusals(List.of(left, right)),
                "两种写法指向同一个方向，合起来不是环");
    }

    /** 组外的 id 不构成边：平台身份由我们作答，不在装载集合里，也不参与「谁先装」。 */
    @Test
    void anEdgeToAnAbsentModIsNotAnEdge() {
        UmIr.Mod mod = mod("alpha", dep("minecraft", "1.20.1", "AFTER"));

        assertEquals(List.of(), OrderingGraph.edgesOf(List.of(mod)), "不在集合里的目标不产生边");
        assertEquals(List.of(), OrderingGraph.refusals(List.of(mod)));
    }

    private static UmIr.Dependency dep(String modId, String range, String ordering) {
        return new UmIr.Dependency(
                modId,
                UmIr.DependencyKind.REQUIRED,
                range,
                new UmIr.Origin("forge", "META-INF/mods.toml", "/dependencies/" + modId),
                ordering);
    }

    private static UmIr.Mod mod(String id, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "forge",
                UmIr.Side.BOTH,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 1L),
                new UmIr.Identity(id, "1.0.0", id, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }
}
