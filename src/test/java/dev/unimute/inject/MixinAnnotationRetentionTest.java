package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.annotation.Annotation;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;

/**
 * 注入注解的**保留期**必须是 {@link RetentionPolicy#RUNTIME}。
 *
 * <p>事故（2026-12-18，`reports/upstream-static-audit.md` 第一条）：我们的 {@code @Inject} 写成
 * {@code CLASS}，上游是 {@code RUNTIME}。走 ASM 读 {@code CLASS} 保留期也读得到，所以主路径一直是绿的；
 * 但模组用反射 {@code Class#getAnnotation(Inject.class)} 拿到的是 {@code null}，**「自建注入清单」
 * 那类路径会把带注解的处理器判成「没有注解」而静默不注入**——我们少做了，而日志里什么都没有。
 *
 * <p>判据两个方向都做：
 * <ul>
 *   <li>正向：反射真的能读到挂在方法上的 {@code @Inject}（不是只看 {@code Retention} 元注解，
 *       那只是断言了声明，没断言「读得到」）；</li>
 *   <li>反向：同一段代码对 {@code CLASS} 保留期的注解**必须读不到**——否则这条判据是常量，
 *       不能证明它在抓什么（双证：拿一个本包内的 {@code @Retention(CLASS)} 注解做对照）。</li>
 * </ul>
 */
class MixinAnnotationRetentionTest {

    /** 对照用：故意写成 {@code CLASS}，它在反射里必须看不见。 */
    @Retention(RetentionPolicy.CLASS)
    @interface ClassRetainedProbe {
    }

    /** 对照用：{@code RUNTIME}，反射必须看得见。 */
    @Retention(RetentionPolicy.RUNTIME)
    @interface RuntimeRetainedProbe {
    }

    /** 被探针标注的方法（注解挂在方法上，与真实用法同形）。 */
    static final class Probe {

        @Inject(method = {"a", "b"}, at = @At("HEAD"))
        @ClassRetainedProbe
        @RuntimeRetainedProbe
        void target() {
        }
    }

    @Test
    void injectIsRuntimeVisibleThroughReflection() throws Exception {
        Annotation read = Probe.class.getDeclaredMethod("target").getAnnotation(Inject.class);
        assertNotNull(read, "反射读不到 @Inject：保留期不是 RUNTIME，模组侧 getAnnotation 会拿到 null");
        assertEquals(RetentionPolicy.RUNTIME, Inject.class.getAnnotation(Retention.class).value(),
                "@Inject 的保留期必须是 RUNTIME（上游即 RUNTIME）");
    }

    @Test
    void theProbeItselfCanTellClassFromRuntime() throws Exception {
        java.lang.reflect.Method target = Probe.class.getDeclaredMethod("target");
        assertNotNull(target.getAnnotation(RuntimeRetainedProbe.class),
                "RUNTIME 保留期在反射里必须看得见，否则这条判据本身失效");
        assertNull(target.getAnnotation(ClassRetainedProbe.class),
                "CLASS 保留期在反射里必须看不见；这条是对照，证明上面的断言不是常量");
    }

    /**
     * 整族的保留期必须与上游**逐条一致**（不是「一律 RUNTIME」——上游 {@code @Mixin}/{@code @Pseudo}/
     * {@code @Interface}/{@code @Intrinsic}/{@code @Dynamic}/{@code @SoftOverride}/{@code @Implements}
     * 本来就是 CLASS）。
     *
     * <p>期望值不是猜的：由 {@code javap -v -cp mixin-0.8.5.jar <注解>} 读出
     * {@code java.lang.annotation.Retention(value=...)} 逐条抄下来（2026-12-18）。
     * 两个方向都覆盖：RUNTIME 组必须看得见（{@code @Inject} 曾错成 CLASS），CLASS 组必须看不见。
     */
    @Test
    void theAnnotationFamilyMatchesUpstreamRetention() {
        java.util.Map<Class<? extends Annotation>, RetentionPolicy> expected = new java.util.LinkedHashMap<>();
        expected.put(Mixin.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.Pseudo.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.Interface.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.Intrinsic.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.Dynamic.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.SoftOverride.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.Implements.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.injection.Coerce.class, RetentionPolicy.CLASS);
        expected.put(org.spongepowered.asm.mixin.Shadow.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.Overwrite.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.Unique.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.Final.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.Mutable.class, RetentionPolicy.RUNTIME);
        expected.put(Inject.class, RetentionPolicy.RUNTIME);
        expected.put(At.class, RetentionPolicy.RUNTIME);
        expected.put(Constant.class, RetentionPolicy.RUNTIME);
        expected.put(Desc.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.Descriptors.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.ModifyArg.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.ModifyArgs.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.ModifyConstant.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.ModifyVariable.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.Redirect.class, RetentionPolicy.RUNTIME);
        expected.put(org.spongepowered.asm.mixin.injection.Slice.class, RetentionPolicy.RUNTIME);

        expected.forEach((type, want) -> {
            Retention retention = type.getAnnotation(Retention.class);
            RetentionPolicy got = retention == null ? RetentionPolicy.CLASS : retention.value();
            assertEquals(want, got, type.getName() + " 的保留期与上游不一致"
                    + "（上游 " + want + "，我们 " + got + "）");
        });
    }
}
