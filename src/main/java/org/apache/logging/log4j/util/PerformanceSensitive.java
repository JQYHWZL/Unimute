package org.apache.logging.log4j.util;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * 标注性能敏感成员（对标 log4j-api 2.19.0 的
 * {@code org.apache.logging.log4j.util.PerformanceSensitive}）。
 *
 * <p>上游原文：{@code @Retention(CLASS)}（没有 @Target、没有 @Documented），
 * 元素 {@code String[] value() default ""}。注解默认值与上游一致。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
@Retention(RetentionPolicy.CLASS)
public @interface PerformanceSensitive {
    String[] value() default "";
}
