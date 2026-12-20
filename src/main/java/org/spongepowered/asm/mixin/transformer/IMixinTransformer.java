/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/mixin/transformer/IMixinTransformer.java
 *
 * 本文件原样抄入后内部化。改动：**按上游补齐到 9 条成员**（原垫片只有 {@code getExtensions}）。
 * 模组实现的 mixin 插件会按上游调用 {@code transformClassBytes}/{@code audit} 一族；缺一条就是 NoSuchMethodError。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.mixin.transformer;

import java.util.List;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.IMixinTransformer}：字节变换入口。
 *
 * <h2>语料证据</h2>
 *
 * <p>7 个制品经 {@code MixinEnvironment#getActiveTransformer()} 取到它，然后调 {@code getExtensions()}
 * （真实用途：把 {@code IExtension} 挂进注入管线）。
 *
 * <p>本运行时的实现见 {@link UnimuteMixinTransformer}：注入在装配期由
 * {@code dev.unimute.inject.InjectionEngine} 成批完成，所以「逐类变换」那几条在这里是**明确的能力缺口**
 * （带码抛），而扩展登记表是真的。
 */
public interface IMixinTransformer {

    void audit(MixinEnvironment environment);

    List<String> reload(String mixinClass, ClassNode classNode);

    boolean computeFramesForClass(MixinEnvironment environment, String name, ClassNode classNode);

    byte[] transformClassBytes(String name, String transformedName, byte[] bytes);

    byte[] transformClass(MixinEnvironment environment, String name, byte[] bytes);

    boolean transformClass(MixinEnvironment environment, String name, ClassNode classNode);

    byte[] generateClass(MixinEnvironment environment, String name);

    boolean generateClass(MixinEnvironment environment, String name, ClassNode classNode);

    IExtensionRegistry getExtensions();
}
