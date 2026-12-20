/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/mixin/transformer/ext/IExtensionRegistry.java
 *
 * 本文件原样抄入后内部化。改动：**成员集换回上游的 4 条**（{@code getExtensions}、{@code getActiveExtensions}、
 * {@code getExtension(Class)}、{@code getSyntheticClassRegistry()}）。
 * 原垫片在这个接口上声明的是 {@code isActive/preApply/postApply/export}——那是 {@link IExtension} 的面，
 * 于是模组写 {@code getActiveTransformer().getExtensions().getExtensions()} 时第一跳就 NoSuchMethodError。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.mixin.transformer.ext;

import java.util.List;
import org.spongepowered.asm.service.ISyntheticClassRegistry;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry}：
 * 扩展点的登记与查询面。
 *
 * <h2>语料证据（45 件 1.20.1 制品）</h2>
 *
 * <p>8 个制品经 {@code IMixinTransformer#getExtensions()} 拿到这个类型，其中真实调用的是
 * {@code getExtensions()} 与 {@code getActiveExtensions()}（模组挂一个 {@code IExtension} 之后确认自己进去了）。
 *
 * <p>实现见 {@link Extensions}——一张有序表加一张「按类查」的索引，不是空壳。
 */
public interface IExtensionRegistry {

    List<IExtension> getExtensions();

    List<IExtension> getActiveExtensions();

    <T extends IExtension> T getExtension(Class<? extends IExtension> extensionClass);

    ISyntheticClassRegistry getSyntheticClassRegistry();
}
