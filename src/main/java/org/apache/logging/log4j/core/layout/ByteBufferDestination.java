package org.apache.logging.log4j.core.layout;

import java.nio.ByteBuffer;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.layout.ByteBufferDestination}：
 * 日志编码的落点（持有缓冲、必要时 flush）。它是 {@link Encoder#encode(Object, ByteBufferDestination)}
 * 的参数类型，模组自定义 layout 时要按它写。
 *
 * <p>上游 {@code javap -p} 原文四个成员：{@code getByteBuffer()}、{@code drain(ByteBuffer)}、
 * {@code writeBytes(ByteBuffer)}、{@code write(byte[], int, int)}。
 */
public interface ByteBufferDestination {

    ByteBuffer getByteBuffer();

    ByteBuffer drain(ByteBuffer buffer);

    void writeBytes(ByteBuffer data);

    void write(byte[] data, int offset, int length);
}
