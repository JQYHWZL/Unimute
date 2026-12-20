package org.spongepowered.asm.mixin.injection;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.util.IMessageSink;

/**
 * 机械移植自 Mixin 0.8.5 的
 * {@code org.spongepowered.asm.mixin.injection.IInjectionPointContext}：注入点**所在的那一处**
 * （哪个方法、哪个注解）的上下文。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface IInjectionPointContext extends IMessageSink, ISelectorContext {
 *   MethodNode getMethod(); AnnotationNode getAnnotationNode();
 * }
 * </pre>
 *
 * <p>{@code getMethod()} 在这里**收窄**成 {@link MethodNode}（{@code ISelectorContext} 那一份返回
 * {@code Object}），与上游一致——协变返回，字节码上会生成一条 bridge 方法，模组按哪一档引用都能解析。
 *
 * <p><b>注意</b>：本接口只声明形状。{@code ISelectorContext} 那一族的
 * {@code getAnnotation}/{@code getSelectorAnnotation}/{@code getSelectorCoordinate}/{@code remap}
 * 我们还没作答（见那个接口的注释），所以实现方仍需自己给它们——这不是本接口的缺口。
 */
public interface IInjectionPointContext extends IMessageSink, ISelectorContext {

    /** 上游原样：注入点所在的方法节点。 */
    MethodNode getMethod();

    /** 上游原样：注入点所在的那条注解（{@code @Inject} 之类）。 */
    AnnotationNode getAnnotationNode();
}
