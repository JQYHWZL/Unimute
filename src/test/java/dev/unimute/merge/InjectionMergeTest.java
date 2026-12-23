package dev.unimute.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Mixin 注入点合并：可叠加的放行并留痕，只能生效一条的拒绝并给见证。
 *
 * <p>口径依据见 {@link InjectionMerge}：{@code @Inject} 是包裹型（同一处可以多条），
 * {@code @Redirect}/{@code @ModifyConstant} 是替换型（一处只能一条，第二家默认静默落空），
 * {@code @Overwrite} 是整段替换（上游直接 already overwritten）。
 */
class InjectionMergeTest {

    private static InjectionMerge.Claim claim(
            String artifact, String mixin, InjectionMerge.Kind kind, String atKind, String atTarget, int ordinal) {
        return claim(artifact, mixin, kind, atKind, atTarget, ordinal, 1000);
    }

    private static InjectionMerge.Claim claim(
            String artifact,
            String mixin,
            InjectionMerge.Kind kind,
            String atKind,
            String atTarget,
            int ordinal,
            int priority) {
        return new InjectionMerge.Claim(
                artifact,
                mixin,
                "net.minecraft.class_310",
                "method_1594",
                "(Lnet/minecraft/class_310;)V",
                kind,
                atKind,
                atTarget,
                ordinal,
                "",
                priority);
    }

    @Test
    void twoInjectsAtTheSamePointStackInsteadOfConflicting() {
        InjectionMerge.Result result = InjectionMerge.merge(List.of(
                claim("alpha.jar", "a/MixinA", InjectionMerge.Kind.INJECT, "HEAD", "", -1),
                claim("beta.jar", "b/MixinB", InjectionMerge.Kind.INJECT, "HEAD", "", -1)));

        assertTrue(result.conflicts().isEmpty(), "@Inject 是包裹型，同一处叠两条全部生效，不是冲突");
        assertEquals(1, result.stacked().size(), "放行也必须留痕");
        assertEquals(List.of("alpha.jar", "beta.jar"), result.stacked().get(0).artifacts());
    }

    @Test
    void twoRedirectsOnTheSameInstructionConflict() {
        InjectionMerge.Result result = InjectionMerge.merge(List.of(
                claim("alpha.jar", "a/MixinA", InjectionMerge.Kind.REDIRECT, "INVOKE",
                        "Lnet/minecraft/class_310;method_1551()V", -1),
                claim("beta.jar", "b/MixinB", InjectionMerge.Kind.REDIRECT, "INVOKE",
                        "Lnet/minecraft/class_310;method_1551()V", -1)));

        assertEquals(1, result.conflicts().size());
        MergeFinding finding = result.conflicts().get(0);
        assertTrue(finding.witnessed());
        LoadRefusal refusal = finding.toRefusal();
        assertEquals(Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT, refusal.code());
        assertEquals(FailureKind.MOD_CONFLICT, refusal.kind());
        assertTrue(refusal.detail().contains("静默落空"), "理由要讲清第二家会怎样消失：" + refusal.detail());
    }

    @Test
    void twoOverwritesOnTheSameMethodConflict() {
        InjectionMerge.Result result = InjectionMerge.merge(List.of(
                claim("alpha.jar", "a/MixinA", InjectionMerge.Kind.OVERWRITE, "", "", -1),
                claim("beta.jar", "b/MixinB", InjectionMerge.Kind.OVERWRITE, "", "", -1)));

        assertEquals(1, result.conflicts().size());
        MergeFinding finding = result.conflicts().get(0);
        assertEquals(List.of("alpha.jar", "beta.jar"), finding.minimalSet());
        assertEquals(Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT, finding.toRefusal().code());
    }

    @Test
    void differentPointsOnTheSameMethodDoNotConflict() {
        InjectionMerge.Result result = InjectionMerge.merge(List.of(
                claim("alpha.jar", "a/MixinA", InjectionMerge.Kind.REDIRECT, "INVOKE",
                        "Lnet/minecraft/class_310;method_1551()V", -1),
                claim("beta.jar", "b/MixinB", InjectionMerge.Kind.REDIRECT, "INVOKE",
                        "Lnet/minecraft/class_310;method_1514()V", -1)));

        assertTrue(result.conflicts().isEmpty(), "两家改的是不同指令，各自落地");
    }

    @Test
    void overwriteWithDistinctPrioritiesLetsTheHigherOneWin() {
        InjectionMerge.Result result = InjectionMerge.merge(List.of(
                claim("alpha.jar", "a/MixinA", InjectionMerge.Kind.OVERWRITE, "", "", -1, 1200),
                claim("beta.jar", "b/MixinB", InjectionMerge.Kind.OVERWRITE, "", "", -1, 900)));

        assertTrue(result.conflicts().isEmpty(),
                "优先级不同是作者自己声明的先后，按上游语义高者生效、低者让位");
        assertEquals(1, result.displaced().size(), "让位这件事必须留痕，不许静默");
        assertTrue(result.displaced().get(0).contains("alpha.jar"));
    }

    @Test
    void overwriteWithoutDescriptorIsUnresolvedNotAConflict() {
        InjectionMerge.Claim bareAlpha = new InjectionMerge.Claim(
                "alpha.jar", "a/MixinA", "net.minecraft.class_310", "method_1594", "",
                InjectionMerge.Kind.OVERWRITE, "", "", -1, "", 1000);
        InjectionMerge.Claim bareBeta = new InjectionMerge.Claim(
                "beta.jar", "b/MixinB", "net.minecraft.class_310", "method_1594", "",
                InjectionMerge.Kind.OVERWRITE, "", "", -1, "", 1000);

        InjectionMerge.Result result = InjectionMerge.merge(List.of(bareAlpha, bareBeta));

        assertTrue(result.conflicts().isEmpty(), "描述符缺了就无法证明是同一个重载，不许判冲突");
        assertEquals(2, result.unresolved().size(), "判不了的每一格都要单独报出来");
        assertTrue(result.stacked().isEmpty(), "判不了的两条不许混进叠加记录（那就成了「放行」）");
    }
}
