/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/IPropertyKey.java
 *
 * 本文件原样抄入后内部化。改动：原垫片声明了 {@code String getName()}，上游这个接口是**空的**（纯标记）。
 * 多出来的抽象方法会让任何一处按上游形态实现的键（{@code Blackboard.Key} 那一类）在链接期失败，
 * 所以按上游收成空接口；我们的键实现见 {@link PropertyStore.Key}。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见同目录 {@code IMixinService.java} 文件头。
 */
package org.spongepowered.asm.service;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.IPropertyKey}：全局属性的键（**空标记接口**）。
 *
 * <p>上游 {@code javap -p} 原文只有一行：{@code public interface org.spongepowered.asm.service.IPropertyKey {}}。
 * 名字与类型是全部约定，键里没有可读的面——键的内容由 {@link IGlobalPropertyService} 的实现自己解释。
 */
public interface IPropertyKey {
}
