package org.apache.logging.log4j.core.impl;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.impl.LocationAware}：
 * 「这条记录/这个配置要求计算调用点位置」的标记。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code boolean requiresLocation()}。
 * {@code LoggerConfig} 实现它，layout 据此决定要不要去取栈帧（取栈帧是每条日志最贵的一步）。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface LocationAware {

    boolean requiresLocation();
}
