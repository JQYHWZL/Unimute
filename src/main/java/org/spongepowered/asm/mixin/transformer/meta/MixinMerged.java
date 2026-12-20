package org.spongepowered.asm.mixin.transformer.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.meta.MixinMerged}：
 * 打在「被合并进目标类的成员」上的标记（谁合进来的、优先级多少）。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.mixin.transformer.meta.MixinMerged extends java.lang.annotation.Annotation {
 *   java.lang.String mixin();
 *   int priority();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个元素 + 运行期保留（上游如此；模组与工具在运行期读它来回答「这个方法是谁合的」）。
 * <b>没实现</b>：无。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.FIELD})
public @interface MixinMerged {

    String mixin();

    int priority();
}
