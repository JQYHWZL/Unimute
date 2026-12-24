package org.spongepowered.asm.mixin.injection.selectors;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorDynamic}：
 * 「可按名字注册的自定义选择器」的标记接口。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorDynamic
 *     extends org.spongepowered.asm.mixin.injection.selectors.ITargetSelector {
 *   @interface SelectorId { String namespace(); String value(); }
 * }
 * </pre>
 *
 * <p><b>实现了</b>：接口本身（没有新增方法，与上游一致）+ 嵌套注解 {@link SelectorId}
 * （运行期保留，注册表按它取名字）。
 *
 * <p><b>没实现</b>：无。
 */
public interface ITargetSelectorDynamic extends ITargetSelector {

    /** 动态选择器的注册名：{@code namespace} + {@code value}。 */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    @interface SelectorId {

        String namespace();

        String value();
    }
    public static interface SelectorAnnotation extends java.lang.annotation.Annotation {
        java.lang.Class value();
    }
}
