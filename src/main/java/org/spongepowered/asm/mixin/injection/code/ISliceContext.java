package org.spongepowered.asm.mixin.injection.code;

import org.spongepowered.asm.mixin.injection.IInjectionPointContext;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.code.ISliceContext}：
 * 「能按 id 报出一条 {@code @Slice}」的上下文（{@code InjectionInfo} 就是它的实现）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface ISliceContext extends IInjectionPointContext {
 *   MethodSlice getSlice(String id);
 * }
 * </pre>
 *
 * <p>模组强转 {@code ((ISliceContext) injectionInfo).getSlice("beforeArrow")} 时判的是这个名字；
 * 我们此前没有这个类型，那条判型永远为假、编译都过不了。
 */
public interface ISliceContext extends IInjectionPointContext {

    /**
     * 上游原样：按 {@code @Slice(id=…)} 取那一段；没有这个 id 时 {@code null}
     * （上游读的是一张 {@code Map}，缺 id 就是缺，不是异常）。
     */
    MethodSlice getSlice(String id);
}
