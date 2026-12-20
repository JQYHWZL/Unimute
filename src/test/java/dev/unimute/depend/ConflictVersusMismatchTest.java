package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 「冲突」与「不匹配」是两件事，判据只差一条：**声明种类 + 范围是否真的命中**。
 *
 * <p>裁定口径（项目经理 2026-12-13）：只有制品**显式声明** {@code breaks}/{@code conflicts} 且条件成立，
 * 才算「依赖冲突」——那属于四类非我方问题；而「必需依赖的版本范围不满足」是**安装侧的不匹配**，
 * 记成冲突会把玩家的安装问题写成两个模组互相排斥，玩家会去找模组作者，而两边作者都没做错。
 *
 * <p>两个方向同钉，唯一变量是**声明种类**（`breaks` vs `depends`）：
 *
 * <ul>
 *   <li>{@code breaks} + 目标在批内 + 范围命中 → {@code DEPENDENCY_CONFLICT}（带最小冲突集 {@code mod + target}）；</li>
 *   <li>{@code depends} + 目标在批内 + 范围不满足 → **不是冲突**（码是安装侧那一条），证明两件事没被合成一件。</li>
 * </ul>
 */
class ConflictVersusMismatchTest {

    @Test
    void breaksDeclarationWhoseRangeMatchesIsAGenuineConflict() {
        UmIr.Mod breaker = mod("sodium", "0.5.13", UmIr.DependencyKind.BREAKS, "iris", "<1.7.6");
        UmIr.Mod target = mod("iris", "1.7.5", null, null, null);

        DependencyGraph.Verdict verdict = DependencyGraph.resolve(List.of(breaker, target),
                new DependencySources(DependencySources.loadedOnly(List.of(breaker, target)).candidates(),
                        java.util.Map.of(), true)).verdict();

        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict, verdict.toString());
        assertEquals(
                DependencyGraph.CODE_DEPENDENCY_CONFLICT,
                refused.refusals().get(0).code(),
                "显式 breaks + 范围命中 = 真冲突：" + refused.refusals());
        assertTrue(
                refused.refusals().get(0).detail().contains("sodium")
                        && refused.refusals().get(0).detail().contains("iris"),
                "人话一行要点名哪个制品、和谁冲突：" + refused.refusals().get(0).detail());
    }

    @Test
    void dependsRangeNotSatisfiedIsAMismatchNotAConflict() {
        // 唯一变量：把 breaks 换成 depends。目标仍在批内，只是版本不在范围内。
        UmIr.Mod requirer = mod("indium", "1.0.36", UmIr.DependencyKind.REQUIRED, "sodium", "~0.4.0");
        UmIr.Mod target = mod("sodium", "0.5.13", null, null, null);

        DependencyGraph.Verdict verdict = DependencyGraph.resolve(List.of(requirer, target),
                new DependencySources(DependencySources.loadedOnly(List.of(requirer, target)).candidates(),
                        java.util.Map.of(), true)).verdict();

        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict, verdict.toString());
        assertEquals(
                DependencyGraph.CODE_DEPENDENCY_MISSING,
                refused.refusals().get(0).code(),
                "版本不满足是安装侧的不匹配，不是「两个模组互相排斥」：" + refused.refusals());
        assertEquals(
                FailureKind.ENVIRONMENT,
                refused.refusals().get(0).kind(),
                "装错了版本是安装侧事实，不是 MOD_CONFLICT、也不是模组写坏（2026-12-20 裁定）："
                        + refused.refusals());
    }

    private static UmIr.Mod mod(
            String id, String version, UmIr.DependencyKind kind, String depId, String range) {
        List<UmIr.Dependency> deps = kind == null
                ? List.of()
                : List.of(new UmIr.Dependency(
                        depId, kind, range, new UmIr.Origin("fabric", id + ".jar!/fabric.mod.json", "/" + depId)));
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 1L),
                new UmIr.Identity(id, version, id, List.of(), List.of()),
                List.of(),
                List.of(),
                deps,
                List.of());
    }
}
