/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/mixin/transformer/ext/IClassGenerator.java
 *
 * 本文件原样抄入后内部化：两条成员与上游一致；无改动。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.mixin.transformer.ext;

import org.objectweb.asm.tree.ClassNode;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.ext.IClassGenerator}：
 * 扩展登记表里的一类「生成器」（accessor 一族按它登记）。
 */
public interface IClassGenerator {

    String getName();

    boolean generate(String name, ClassNode node);
}
