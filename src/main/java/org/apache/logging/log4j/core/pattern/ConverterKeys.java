package org.apache.logging.log4j.core.pattern;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 转换器（pattern converter）的键名表（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.pattern.ConverterKeys}）。
 *
 * <p>上游原文：{@code @Retention(RUNTIME) @Target(TYPE) String[] value();}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ConverterKeys {
    String[] value();
}
