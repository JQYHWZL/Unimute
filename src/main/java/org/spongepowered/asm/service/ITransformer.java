/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/ITransformer.java
 *
 * 本文件原样抄入后内部化：上游只有两条成员，逐条一致；无改动。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.service;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.ITransformer}：注入引擎侧一个变换器的身份面。
 *
 * <p>{@code javap -p} 原文两条：{@code getName()}、{@code isDelegationExcluded()}，与这里一致。
 */
public interface ITransformer {

    String getName();

    boolean isDelegationExcluded();
}
