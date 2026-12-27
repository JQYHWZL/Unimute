package org.apache.logging.log4j.core.config.plugins;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.apache.logging.log4j.core.config.plugins.visitors.PluginAttributeVisitor;
import org.apache.logging.log4j.util.Strings;

/**
 * 插件属性（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.PluginAttribute}）。
 *
 * <p>上游原文：{@code @Documented @Retention(RUNTIME) @Target({PARAMETER, FIELD})
 * @PluginVisitorStrategy(PluginAttributeVisitor.class)}，各元素的默认值与上游一致。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.PARAMETER, ElementType.FIELD})
@PluginVisitorStrategy(PluginAttributeVisitor.class)
public @interface PluginAttribute {

    boolean defaultBoolean() default false;

    byte defaultByte() default 0;

    char defaultChar() default 0;

    Class<?> defaultClass() default Object.class;

    double defaultDouble() default 0.0d;

    float defaultFloat() default 0.0f;

    int defaultInt() default 0;

    long defaultLong() default 0L;

    short defaultShort() default 0;

    String defaultString() default Strings.EMPTY;

    String value();

    boolean sensitive() default false;
}
