/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/ISyntheticClassInfo.java
 *
 * 本文件原样抄入后内部化：四条成员与上游一致；无改动。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.service;

import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.ISyntheticClassInfo}：合成类（accessor 等生成类）的信息面。
 */
public interface ISyntheticClassInfo {

    IMixinInfo getMixin();

    String getName();

    String getClassName();

    boolean isLoaded();
}
