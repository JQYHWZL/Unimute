/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/IGlobalPropertyService.java
 *
 * 本文件原样抄入后内部化。改动：**签名改正**——原垫片用的是 {@code getProperty(String)} 一族（以字符串为键），
 * 上游以 {@code IPropertyKey} 为键；模组按上游签名链接，字符串键版在本运行时里一条都对不上。
 * 五个成员与上游 {@code javap -p} 逐条同描述符。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见同目录 {@code IMixinService.java} 文件头（与本文件同一许可）。
 */
package org.spongepowered.asm.service;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.IGlobalPropertyService}：跨阶段的全局属性袋。
 *
 * <h2>语料证据</h2>
 *
 * <p>25 个制品引用这个类型，4 个制品真实调用 {@code resolveKey}。模组用它在自己两个阶段之间传状态
 * （典型形态：{@code IPropertyKey k = MixinService.getGlobalPropertyService().resolveKey("mymod.x");}）。
 *
 * <h2>与原垫片的差别（这是本文件存在的理由）</h2>
 *
 * <p>原垫片声明的是 {@code Object getProperty(String)} 一族与 {@code IPropertyKey getPropertyKey(String)}；
 * 上游是键对象版：{@code resolveKey(String)} 造键，其余四个都以 {@code IPropertyKey} 为第一个参数。
 * 两版在字节码上没有任何一条能对上——模组按上游写，链接期就是 {@code NoSuchMethodError}，
 * 而且发生在取得属性服务之后（已经过了「有没有这个类」那道检查），看起来像我们的运行时坏了。
 *
 * <p>实现见 {@link PropertyStore}（我们自己的实现：一张哈希表 + 键对象，上游 {@code Blackboard} 的语义）。
 */
public interface IGlobalPropertyService {

    IPropertyKey resolveKey(String name);

    <T> T getProperty(IPropertyKey key);

    void setProperty(IPropertyKey key, Object value);

    <T> T getProperty(IPropertyKey key, T defaultValue);

    String getPropertyString(IPropertyKey key, String defaultValue);
}
