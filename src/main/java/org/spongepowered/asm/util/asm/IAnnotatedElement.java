package org.spongepowered.asm.util.asm;

import java.lang.annotation.Annotation;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.asm.IAnnotatedElement}：
 * 「按注解类型取一个注解句柄」。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code getAnnotation(Class)} 在语料里被真实调用，返回 {@link IAnnotationHandle}。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.util.asm.IAnnotatedElement {
 *   IAnnotationHandle getAnnotation(java.lang.Class&lt;? extends java.lang.annotation.Annotation&gt;);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：唯一的方法。<b>没实现</b>：无。
 *
 * <p>上游对「没有这个注解」的答案是一个 {@code exists() == false} 的句柄、**不是 null**；
 * 这条语义写在 {@link IAnnotationHandle#exists()} 上，实现方必须照此作答。
 */
public interface IAnnotatedElement {

    IAnnotationHandle getAnnotation(Class<? extends Annotation> annotationClass);
}
