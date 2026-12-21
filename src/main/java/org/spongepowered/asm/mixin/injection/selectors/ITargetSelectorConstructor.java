package org.spongepowered.asm.mixin.injection.selectors;

/**
 * 机械移植自 Mixin 0.8.5 的
 * {@code org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorConstructor}：
 * 「可以被当作构造器引用」的选择器（{@code <init>} 那一支）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface ITargetSelectorConstructor extends ITargetSelectorByName {
 *   String toCtorType(); String toCtorDesc();
 * }
 * </pre>
 *
 * <p>模组（尤其是 {@code @Redirect} 一族）对它做 {@code instanceof}/{@code checkcast}，
 * 判的是这个名字；我们此前没有这个类型，那条判型永远为假。
 */
public interface ITargetSelectorConstructor extends ITargetSelectorByName {

    /** 上游原样：构造出来的那个类型（{@code getReturnType()} 优先，其次 owner/desc）。 */
    String toCtorType();

    /** 上游原样：返回类型改成 {@code V} 的描述符（构造器的调用返回 void）。 */
    String toCtorDesc();
}
