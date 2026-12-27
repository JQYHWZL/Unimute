package org.apache.logging.log4j.spi;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.Terminable}：
 * 「可以自我终止」的上下文（重配置之后旧上下文由它收尾）。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code void terminate()}。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface Terminable {

    void terminate();
}
