package org.apache.logging.log4j.core.config.plugins;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 插件元素的别名列表（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.PluginAliases}）。
 *
 * <p>上游原文：{@code @Documented @Retention(RUNTIME) @Target({PARAMETER, TYPE, FIELD}) String[] value();}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.PARAMETER, ElementType.TYPE, ElementType.FIELD})
public @interface PluginAliases {
    String[] value();
}
