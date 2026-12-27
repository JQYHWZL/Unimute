package org.apache.logging.log4j.core.config.plugins;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.apache.logging.log4j.util.Strings;

/**
 * 标记一个类为 Log4j 插件（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.Plugin}）。
 *
 * <p>上游原文：{@code @Documented @Retention(RUNTIME) @Target(TYPE)}，元素 {@code name()}/{@code category()} 必填，
 * {@code elementType()} 默认 {@code EMPTY}、{@code printObject()}/{@code deferChildren()} 默认 {@code false}，
 * 常量 {@code EMPTY = Strings.EMPTY}。注解默认值与上游逐条一致。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Plugin {

    String EMPTY = Strings.EMPTY;

    String name();

    String category();

    String elementType() default EMPTY;

    boolean printObject() default false;

    boolean deferChildren() default false;
}
