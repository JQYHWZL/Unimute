package dev.unimute.inject.redirect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.AtKind;
import dev.unimute.inject.InjectionKind;
import dev.unimute.inject.InjectionPlan;
import dev.unimute.inject.InjectionPoint;
import dev.unimute.inject.SourceRef;
import dev.unimute.inject.injectAt.TransformFixtures;
import dev.unimute.inject.injectAt.TransformResult;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @At(ordinal)} 先于 {@code require/expect} 收窄：上游在取点阶段应用 ordinal，
 * 计数核的是**收窄之后**剩下的注入点数。
 *
 * <p>次序反过来时，{@code @Redirect(expect = 1)} + {@code @At(ordinal = 0)} 落在「同一调用出现 3 次」的方法上，
 * 会按 3 判 expect 不符并整类回滚——正常模组被误杀，理由却写成「作者预期不符」。
 */
class RedirectOrdinalBeforeCountTest {

    private static final String RENDER_SYSTEM = TransformFixtures.RENDER_SYSTEM;
    private static final String GATE_TARGET = TransformFixtures.RENDER_GATE;
    private static final String RUN_GATE = "run(Lcom/mojang/blaze3d/systems/RenderSystem;)Z";
    private static final String HANDLER = "redirect(L" + RENDER_SYSTEM + ";)Z";

    @Test
    void ordinalIsAppliedBeforeExpectSoOneChosenSiteSatisfiesExpectOne() {
        byte[] host = TransformFixtures.host("run", "(L" + RENDER_SYSTEM + ";)Z", TransformFixtures.renderGate(3));

        TransformResult result = RedirectTransform.apply(host, List.of(plan(0, 1)),
                TransformFixtures.handlers(TransformFixtures.handlerClass(TransformFixtures.HANDLER, HANDLER)));

        TransformResult.Transformed transformed = assertInstanceOf(TransformResult.Transformed.class, result,
                "ordinal=0 收窄成 1 处后，expect=1 应当成立；按收窄前的 3 处判会误报 EXPECT_MISMATCH");
        assertEquals(1, transformed.sites().size(), transformed.sites().toString());
        assertEquals(1, TransformFixtures.calls(
                transformed.bytes(), RUN_GATE, "bench/Handler", "redirect", "(L" + RENDER_SYSTEM + ";)Z"));
    }

    @Test
    void expectStillCatchesTheUntouchedSitesWhenOrdinalIsAbsent() {
        byte[] host = TransformFixtures.host("run", "(L" + RENDER_SYSTEM + ";)Z", TransformFixtures.renderGate(3));

        TransformResult result = RedirectTransform.apply(host, List.of(plan(null, 1)),
                TransformFixtures.handlers(TransformFixtures.handlerClass(TransformFixtures.HANDLER, HANDLER)));

        TransformResult.Rejected rejected = assertInstanceOf(TransformResult.Rejected.class, result,
                "没有 ordinal 时 3 处命中 vs expect=1 仍必须拒绝——这条用例守住「计数没有被一并放宽」");
        assertTrue(rejected.rejections().get(0).code().name().contains("EXPECT"),
                rejected.rejections().toString());
    }

    /** 一条 {@code @Redirect} 计划：ordinal 可空，expect 固定为 1。 */
    private static InjectionPlan plan(Integer ordinal, int expect) {
        return new InjectionPlan(
                TransformFixtures.HOST,
                "run",
                Optional.of("(L" + RENDER_SYSTEM + ";)Z"),
                InjectionKind.REDIRECT,
                HANDLER,
                Optional.of(new InjectionPoint(
                        AtKind.INVOKE, Optional.of(GATE_TARGET),
                        ordinal == null ? OptionalInt.empty() : OptionalInt.of(ordinal))),
                Optional.empty(),
                new SourceRef(TransformFixtures.HOST + "$Mixin", "@Redirect", HANDLER),
                false,
                "run(L" + RENDER_SYSTEM + ";)Z",
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.of(expect),
                Optional.empty(),
                OptionalInt.empty(),
                Optional.empty());
    }
}
