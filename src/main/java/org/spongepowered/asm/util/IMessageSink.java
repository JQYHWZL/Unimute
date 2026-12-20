package org.spongepowered.asm.util;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.IMessageSink}：
 * 「能接一条诊断消息」的东西（注入点、选择器上下文都实现它）。
 *
 * <p>上游 {@code javap} 原文：{@code public abstract void addMessage(java.lang.String, java.lang.Object...)}。
 * 消息格式串与参数分离，因为调用方要按 {@code String.format} 的语义偶合参数——拼好再传会把
 * 「参数里本来就有 {@code %s}」变成格式错。
 *
 * <p>没有未实现成员：本接口只有一个方法。
 */
public interface IMessageSink {

    /**
     * 上游原样：收下一条消息。
     *
     * @param format 格式串（{@code String.format} 语义）
     * @param args 参数
     */
    void addMessage(String format, Object... args);
}
