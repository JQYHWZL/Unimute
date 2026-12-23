package org.spongepowered.asm.mixin.injection;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/**
 * 上游 {@code @Inject} 的最小垫片。已实现 {@link #method()}、{@link #at()}、{@link #cancellable()}、
 * {@link #locals()}；未实现的元素（{@code slice}、{@code require}、{@code expect}、{@code id}、
 * {@code remap}）由 {@code dev.unimute.inject.InjectParser} 显式拒绝，而不是静默忽略——
 * 「带着不生效的注解」比「拒绝」危险。
 *
 * <p>{@code locals()} 是上游 {@code Inject.java:209} 的 {@code LocalCapture locals() default
 * LocalCapture.NO_CAPTURE}，语义在注入层（{@code dev.unimute.inject.LocalsCapture}）已经落地；这里只补
 * 声明，缺了它宿主自己的钩子连「我要捕获局部变量」都写不出来。
 */
// 保留期必须是 RUNTIME（上游就是 RUNTIME）。写成 CLASS 时，模组用反射
// Class#getAnnotation(Inject.class) 读到的是 null ——「自建注入清单」那类路径会把带注解的处理器
// 判成「没有注解」而静默不注入；而走 ASM 读 CLASS 依然读得到，两条路径一个看得见一个看不见，
// 这正是这个错长期没被发现的原因。由 reports/upstream-static-audit.md 与 MixinAnnotationRetentionTest 钉住。
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Inject {

    /**
     * 目标方法的选择器：方法名，或 {@code 名+描述符}。
     *
     * <p><b>类型必须是数组</b>：上游 mixin 0.8.5 的原文是 {@code method ()[Ljava/lang/String;}
     * （{@code javap -p -s}，access 带 {@code ACC_ANNOTATION}）。写成单体 {@code String} 时，
     * {@code @Inject(method = {"a","b"})} 这种多目标形态在注解值上是**数组**，与我们声明的类型不符，
     * 模组侧链接/读取会落到「一个目标都没有」。
     *
     * <p>单体写法 {@code @Inject(method = "a")} 在数组类型下依然合法（单元素数组），所以不需要保留两套。
     */
    String[] method() default {};

    /**
     * 注入点。**类型必须是数组**：上游 mixin 0.8.5 的原文是 {@code at ()[Lorg/spongepowered/asm/mixin/injection/At;}
     * （{@code javap -p -s}）。写成单体 {@code At} 时，模组侧任何反射读 {@code @Inject}（{@code getAnnotations()}、
     * {@code toString()}）都会撞 {@code AnnotationTypeMismatchException}；而 {@code @At} 写成单数在数组类型下
     * 依然合法（单元素数组），所以不需要保留两套。
     *
     * <p>缺省值仍是上游的 {@code @At("HEAD")}（数组的单元素缺省写法）。
     */
    At[] at() default @At("HEAD");

    /** 处理器能否调用 {@code ci.cancel()} 提前返回。 */
    boolean cancellable() default false;

    /**
     * 落点处的局部变量捕获模式（上游 {@code Inject.java:209}）。
     *
     * <p>上游缺省 {@code NO_CAPTURE}；写 {@code CAPTURE_FAILHARD} 时处理器多在
     * {@code CallbackInfo}/ {@code CallbackInfoReturnable} 之后按帧顺序声明若干局部变量，
     * 捕获不到由变换层带码拒绝，不静默跳过。
     */
    LocalCapture locals() default LocalCapture.NO_CAPTURE;
}
