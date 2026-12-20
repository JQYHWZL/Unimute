package org.spongepowered.asm.mixin.injection;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.Group}：把几个注入点绑成一组，
 * 要求这一组的命中数落在 {@code [min, max]} 里。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.mixin.injection.Group extends java.lang.annotation.Annotation {
 *   java.lang.String name();
 *   int min();
 *   int max();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：三个元素 + {@code @Retention(RUNTIME)} + {@code @Target(METHOD)}。
 * 保留策略必须是运行期：注入期要读得到；写成 CLASS 会让它在运行期消失。
 *
 * <p><b>没实现</b>：无。注解类型本身没有行为。
 *
 * <p>本仓的 {@code InjectionPlanParser} 早已按描述符认得 {@code @Group}（只给一组注入加计数要求、
 * 不声明注入），这里是**补齐类型**，让模组字节码链接得到它。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Group {

    String name() default "";

    int min() default -1;

    int max() default -1;
}
