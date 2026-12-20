/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/ITransformerProvider.java
 *
 * 本文件原样抄入后内部化：三条成员与上游一致；无改动。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.service;

import java.util.Collection;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.ITransformerProvider}：宿主登记的变换器清单
 * （{@code IMixinService#getTransformerProvider()} 返回它）。
 */
public interface ITransformerProvider {

    Collection<ITransformer> getTransformers();

    Collection<ITransformer> getDelegatedTransformers();

    void addTransformerExclusion(String name);
}
