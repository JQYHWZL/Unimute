package net.fabricmc.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.api.EnvironmentInterfaces}：
 * {@link EnvironmentInterface} 的容器，通常由编译器按 {@code @Repeatable} 隐式生成。
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照——{@code @Retention(CLASS)}、
 * {@code @Target(TYPE)}、{@code @Documented}，一个成员 {@link #value()}。
 *
 * <p>已实现：成员类型。未实现成员：无（容器注解，语义在 {@link EnvironmentInterface} 上）。
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
@Documented
public @interface EnvironmentInterfaces {

    /** 这个类上声明的全部 {@link EnvironmentInterface}。 */
    EnvironmentInterface[] value();
}
