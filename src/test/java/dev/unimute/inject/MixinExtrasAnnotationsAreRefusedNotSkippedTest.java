package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * MixinExtras 的两族注解**不许被静默跳过**：不支持就带码说清，且理由要点出注解全名。
 *
 * <p>来由：{@code InjectionPlanParser} 的分派循环对「不是注入声明」的注解直接 {@code continue}——
 * MixinExtras 的命名空间不在那份判据里，于是它们既没有计划、也没有拒绝，玩家少了功能而日志里一行都没有。
 * 这与「静默少做不合法」正面冲突。
 *
 * <p><b>这条用例的证伪方向是「把判据改回原样」</b>：只要有人把 {@code isInjectionDeclaration} 缩回
 * 只认 {@code org/spongepowered/…/injection/**} 与 {@code gen/}，两条 MixinExtras 断言立刻变红——
 * 它证明的不是「现在能进 rejections」，而是「不会再一次被静默丢掉」。
 */
class MixinExtrasAnnotationsAreRefusedNotSkippedTest {

    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/WrapOperation;";
    private static final String LOCAL = "Lcom/llamalad7/mixinextras/sugar/Local;";

    private static List<InjectionRejection> rejectionsOf(String annotation) {
        InjectionPlanResult result = new InjectionPlanParser().parse(
                MixinFixture.of("com.example.mixin.MixinExtrasProbe")
                        .targets("bench.Host")
                        .handler("onCall", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, annotation,
                                elements -> elements.selectors("tick()V"))
                        .build(),
                TargetMethodInventory.of(Map.of("bench.Host", Set.of("tick()V"))));
        return result instanceof InjectionPlanResult.Rejected rejected
                ? rejected.rejections()
                : ((InjectionPlanResult.Accepted) result).rejections();
    }

    private static boolean named(List<InjectionRejection> rejections, String needle) {
        return rejections.stream().anyMatch(rejection -> rejection.reason().contains(needle));
    }

    @Test
    void anUnsupportedInjectorIsRefusedWithItsFullyQualifiedName() {
        List<InjectionRejection> rejections = rejectionsOf(WRAP_OPERATION);

        assertTrue(named(rejections, "@com.llamalad7.mixinextras.injector.WrapOperation"),
                "注入器族不支持时必须带码拒绝，理由里带全限定名（不是笼统的「注入没做」）：" + rejections);
    }

    @Test
    void anUnsupportedSugarAnnotationIsRefusedWithItsFullyQualifiedName() {
        List<InjectionRejection> rejections = rejectionsOf(LOCAL);

        assertTrue(named(rejections, "@com.llamalad7.mixinextras.sugar.Local"),
                "参数捕获族与注入器族同样不支持，处理必须一致——不许这一族被静默跳过：" + rejections);
    }

    @Test
    void theNativeInjectAnnotationStillGoesThroughItsParser() {
        InjectionPlanResult result = new InjectionPlanParser().parse(
                MixinFixture.of("com.example.mixin.NativeProbe")
                        .targets("bench.Host")
                        .handler("onTick", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, INJECT,
                                elements -> elements.selectors("tick()V").atElement("HEAD", "value", 1))
                        .build(),
                TargetMethodInventory.of(Map.of("bench.Host", Set.of("tick()V"))));

        // 这一条只判「扩门有没有误伤原版注解」：解析结局是 Accepted 还是 Rejected 不在本用例判据内
        // （夹具的处理器签名本身可能不合法），唯一要看的是**没有**把它记成「未映射注解」——
        // 判据按码取，不按文案取：`@Inject` 的其它拒绝理由（如 at 缺 value）不该命中这一条。
        List<InjectionRejection> rejections = result instanceof InjectionPlanResult.Rejected rejected
                ? rejected.rejections()
                : ((InjectionPlanResult.Accepted) result).rejections();
        assertTrue(rejections.stream().noneMatch(rejection -> rejection.code() == InjectionRejectionCode.UNMAPPED_ANNOTATION),
                "扩门不许把原版注入注解也拦成未映射：" + rejections);
    }
}
