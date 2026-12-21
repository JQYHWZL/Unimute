package org.spongepowered.asm.mixin.injection.selectors;

import org.spongepowered.asm.mixin.refmap.IMixinContext;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.ISelectorContext}
 * 声明面：选择器解析时「我现在处在哪个 mixin、哪个方法」的上下文。
 *
 * <p><b>已声明</b>：{@code getParent}、{@code getMixin}、{@code getMethod}——语料引用过这三个。
 * <b>未声明</b>：{@code getAnnotation}、{@code getSelectorAnnotation}、{@code getSelectorCoordinate}、
 * {@code remap}——要 {@code IAnnotationHandle} 与重映射语义（我们没作答的类型）。
 */
public interface ISelectorContext {

    /** 上游: 外层上下文（嵌套选择器链）。 */
    ISelectorContext getParent();

    /** 上游: 当前 mixin 上下文。 */
    IMixinContext getMixin();

    /** 上游: 当前方法节点（上游返回 {@code Object}，实现类是 ASM 的 MethodNode）。 */
    Object getMethod();

    /** 上游: 当前注解的句柄形态（没有注解时实现方给 {@code null}）。 */
    org.spongepowered.asm.util.asm.IAnnotationHandle getAnnotation();

    /** 上游: 选择器所在的那条注解（这一层常常没有，实现方给 {@code null}）。 */
    org.spongepowered.asm.util.asm.IAnnotationHandle getSelectorAnnotation();

    /** 上游: 选择器坐标（{@code leaf} 决定要不要末段）。没有坐标时实现方给 {@code null}。 */
    String getSelectorCoordinate(boolean leaf);

    /** 上游: 把一条引用按当前 mixin 的 refmap 重映射。 */
    String remap(String reference);
}
