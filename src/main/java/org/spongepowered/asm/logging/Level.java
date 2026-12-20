/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/logging/Level.java
 *
 * 本文件原样抄入后内部化：只保留上游的六个枚举常量与顺序（{@code FATAL,ERROR,WARN,INFO,DEBUG,TRACE}），
 * 没有增加也没有减少——顺序本身是 {@code ILogger} 分流判据的一部分（{@code Level} 的比较依赖声明序）。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.logging;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.logging.Level}：日志级别。
 *
 * <p>声明序即严重度序（{@code FATAL} 最重）。{@code javap -p} 原文只有这六个常量加 {@code values()}/{@code valueOf}，
 * 与这里一致。
 */
public enum Level {

    FATAL,

    ERROR,

    WARN,

    INFO,

    DEBUG,

    TRACE
}
