package net.fabricmc.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.api.EnvironmentInterface}：
 * 「这个类只在指定侧实现某个接口」。
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照，字段与元注解一字不落：
 * {@code @Retention(CLASS)}、{@code @Repeatable(EnvironmentInterfaces.class)}、{@code @Target(TYPE)}、
 * {@code @Documented}，以及两个成员 {@link #value()}、{@link #itf()}。
 *
 * <h2>为什么保留 {@code CLASS} 保留期而不是改成 {@code RUNTIME}</h2>
 * <p>上游的 loader 在<b>类加载期改写字节</b>时读它（把 {@code implements} 里的接口按侧别摘掉），
 * 所以它只需要进 class 文件、不需要进运行期反射。改成 {@code RUNTIME} 会改变注解的可见面
 * （模组若按 {@code getAnnotations()} 判会多出一条），而语义上我们并不在运行期读它。
 *
 * <p>已实现：两个成员的类型与默认值（没有默认值，上游也没有）。未实现成员：无——注解只有形状，
 * 真正的语义由注入/改写侧消费；我们目前不做这条改写（属能力缺口，见启动摘要的「放弃了什么」）。
 */
@Retention(RetentionPolicy.CLASS)
@Repeatable(EnvironmentInterfaces.class)
@Target(ElementType.TYPE)
@Documented
public @interface EnvironmentInterface {

    /** 只在这个侧别上实现该接口。 */
    EnvType value();

    /** 被按侧别摘掉的接口。 */
    Class<?> itf();
}
