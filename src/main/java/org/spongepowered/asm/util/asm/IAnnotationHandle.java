package org.spongepowered.asm.util.asm;

import java.util.List;
import org.objectweb.asm.Type;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.asm.IAnnotationHandle}：
 * 一个注解的「可读句柄」（可能不存在）。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code getValue()} 在语料里被真实调用。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.util.asm.IAnnotationHandle {
 *   boolean exists();
 *   java.lang.String getDesc();
 *   java.lang.Object getValue();
 *   org.objectweb.asm.Type getTypeValue(java.lang.String);
 *   IAnnotationHandle getAnnotation(java.lang.String);
 *   java.util.List&lt;IAnnotationHandle&gt; getAnnotationList(java.lang.String);
 *   java.util.List&lt;org.objectweb.asm.Type&gt; getTypeList(java.lang.String);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表七条（接口，无默认体）。
 * <b>没实现</b>：{@code getValue(String)} 与 {@code getBoolean/getInt/…} 一族带名字的取值——
 * 它们服务于 Mixin 自己的注解读取器，语料零引用。
 */
public interface IAnnotationHandle {

    /** 上游语义：句柄**总存在**，注解不存在由这里答 {@code false}（不是返回 null）。 */
    boolean exists();

    String getDesc();

    Object getValue();

    Type getTypeValue(String key);

    IAnnotationHandle getAnnotation(String key);

    List<IAnnotationHandle> getAnnotationList(String key);

    List<Type> getTypeList(String key);
}
