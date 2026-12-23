package org.apache.logging.log4j.status;

import org.apache.logging.log4j.Level;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.status.StatusListener}：状态日志的接收方
 * （上游用它把状态事件同时打屏、写文件、留给管理端回放）。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface StatusListener extends java.io.Closeable, java.util.EventListener {
 *   void log(StatusData data);
 *   Level getStatusLevel();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两条方法都声明（接口无方法体可言）。
 *
 * <p><b>没实现</b>：无——{@code close()} 继承自 {@code Closeable}，实现方自己给。
 */
public interface StatusListener extends java.io.Closeable, java.util.EventListener {

    void log(StatusData data);

    Level getStatusLevel();
}
