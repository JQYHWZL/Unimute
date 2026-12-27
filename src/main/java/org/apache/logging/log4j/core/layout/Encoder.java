package org.apache.logging.log4j.core.layout;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.layout.Encoder}：
 * 「把一条日志编码进 {@link ByteBufferDestination}」的编码器（{@code Layout} 的父接口之一）。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code void encode(T, ByteBufferDestination)}。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface Encoder<T> {

    void encode(T source, ByteBufferDestination destination);
}
