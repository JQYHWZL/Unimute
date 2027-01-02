package dev.unimute.upstream;

import java.util.Set;

/**
 * Mixin 注解/枚举的**字节码描述符**：一张表，全仓引用。
 *
 * <h2>为什么要有这一处</h2>
 *
 * <p>这些描述符此前在十余个类里各写一份：`convert.MixinClassReader` 七个、`preflight.version.ArtifactScan`
 * 一张白名单、`inject.InjectionEngine` 一个集合、`inject.arg.ArgInjectionParser` 三个、
 * `convert.member.MemberAnnotations` 一个枚举、以及每支解析器自己那一个。它们描述的是**上游事实**
 * （Mixin 把这个注解登记在哪个包下），不归任何一层；写多份的后果不是「重复」而是「拼错一个字母、
 * 那一条判据从此恒不命中」，而「查不到」与「模组没写」在报表上长得一模一样。
 *
 * <p><b>本类只放名字，不放判据</b>：谁在什么条件下认哪个注解，仍归各自的扫描器/解析器。
 */
public final class MixinAnnotations {

    /** {@code @Mixin}：类级注解，声明「这个类是注入用的」。 */
    public static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    /** {@code @Shadow}：引用宿主已有成员。 */
    public static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    /** {@code @Overwrite}：整方法覆写。 */
    public static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    /** {@code @Final}：被影子的成员在宿主里是 final。 */
    public static final String FINAL = "Lorg/spongepowered/asm/mixin/Final;";

    /** {@code @Mutable}：被影子的 final 成员在运行期可被改写。 */
    public static final String MUTABLE = "Lorg/spongepowered/asm/mixin/Mutable;";

    /** {@code @Unique}：Mixin 私有成员，不并入宿主类。 */
    public static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";

    /** {@code @Pseudo}：目标类缺席时按「软失败」处理。 */
    public static final String PSEUDO = "Lorg/spongepowered/asm/mixin/Pseudo;";

    /** {@code @Implements}：类级，声明目标类要实现的接口（软实现，接口由混入类给出）。 */
    public static final String IMPLEMENTS = "Lorg/spongepowered/asm/mixin/Implements;";

    /** {@code @Interface}：{@code @Implements.value} 的载体（iface / prefix / unique）。 */
    public static final String INTERFACE = "Lorg/spongepowered/asm/mixin/Interface;";

    /** {@code @Accessor}：生成的字段读写桥。 */
    public static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";

    /** {@code @Invoker}：生成的方法调用桥。 */
    public static final String INVOKER = "Lorg/spongepowered/asm/mixin/gen/Invoker;";

    /** {@code @Inject}：注入点。 */
    public static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";

    /** {@code @Redirect}：重定向调用/字段访问。 */
    public static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";

    /** {@code @ModifyArg}：改一个实参。 */
    public static final String MODIFY_ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";

    /** {@code @ModifyArgs}：改整组实参（MixinExtras 家族的入口注解仍在 Mixin 包下）。 */
    public static final String MODIFY_ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;";

    /** {@code @ModifyVariable}：改一个局部变量。 */
    public static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";

    /** {@code @ModifyConstant}：改常量。 */
    public static final String MODIFY_CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";

    /** {@code @Slice}：注入点切片边界。 */
    public static final String SLICE = "Lorg/spongepowered/asm/mixin/injection/Slice;";

    /** {@code @At}：注入点描述。 */
    public static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";

    /** {@code @Coerce}：处理器参数的强制转换声明。 */
    public static final String COERCE = "Lorg/spongepowered/asm/mixin/injection/Coerce;";

    /** {@code CallbackInfo}：void 注入点处理器形参类型（上游真实现里出现的描述符）。 */
    public static final String CALLBACK_INFO = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    /** {@code CallbackInfoReturnable}：有返回值的注入点处理器形参类型。 */
    public static final String CALLBACK_INFO_RETURNABLE =
            "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";

    /** {@code MixinInner}：内嵌类生成器用的注解。 */
    public static final String MIXIN_INNER = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinInner;";

    /** 注入家族（白名单）：能带 {@code method=}/{@code at=} 的那五个。 */
    public static final Set<String> INJECTION_FAMILY = Set.of(
            INJECT, REDIRECT, MODIFY_ARG, MODIFY_ARGS, MODIFY_VARIABLE, MODIFY_CONSTANT);

    /** {@code @Debug}：这一族注解的调试元信息（我们的解析不依赖它，但扫描时按上游名字认）。 */
    public static final String DEBUG = "Lorg/spongepowered/asm/mixin/Debug;";

    /** {@code @Group}：MixinExtras 的注入分组名（上游把分组挂在 Mixin 包下）。 */
    public static final String GROUP = "Lorg/spongepowered/asm/mixin/injection/Group;";

    /** {@code Args}：{@code @ModifyArgs} 处理器收到的实参数组类型（参数描述符，不是注解）。 */
    public static final String ARGS = "Lorg/spongepowered/asm/mixin/injection/invoke/arg/Args;";

    /** 回调参数类型（{@code CallbackInfo}/{@code CallbackInfoReturnable}…）的包前缀。 */
    public static final String CALLBACK_PREFIX = "Lorg/spongepowered/asm/mixin/injection/callback/";

    /** 表里全部描述符（用例拿它核「代码里出现的每个描述符都在表里」）。 */
    public static final Set<String> ALL = Set.of(MIXIN, SHADOW, OVERWRITE, FINAL, MUTABLE, UNIQUE, PSEUDO,
            IMPLEMENTS, INTERFACE,
            ACCESSOR, INVOKER, INJECT, REDIRECT, MODIFY_ARG, MODIFY_ARGS, MODIFY_VARIABLE, MODIFY_CONSTANT,
            SLICE, AT, COERCE, DEBUG, GROUP, ARGS, CALLBACK_INFO, CALLBACK_INFO_RETURNABLE, MIXIN_INNER);

    private MixinAnnotations() {
    }
}
