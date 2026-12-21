package org.spongepowered.asm.mixin.struct;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.injection.IInjectionPointContext;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.mixin.refmap.IMixinContext;
import org.spongepowered.asm.util.asm.IAnnotationHandle;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.struct.AnnotatedMethodInfo}：
 * 「一个注在方法上的 mixin 注解」的上下文基类（{@code InjectionInfo} 的祖父）。
 *
 * <p>上游 {@code javap -p} 原文（0.8.5）：{@code public class AnnotatedMethodInfo implements
 * IInjectionPointContext}，成员 11 个（含编译器生成的 {@code Object getMethod()} 桥）。
 *
 * <p><b>已实现</b>：全部声明面。{@code getParent}/{@code getSelectorAnnotation}/
 * {@code getSelectorCoordinate} 上游给的就是 {@code null}（这一层没有外层上下文、没有选择器注解、
 * 没有坐标）；{@code remap} 转调 {@code IMixinContext#getReferenceMapper()}；{@code addMessage} 收进
 * 本对象的 {@code messages} 列表。
 *
 * <p>为什么必须存在：{@code SpecialMethodInfo extends AnnotatedMethodInfo}、{@code InjectionInfo
 * extends SpecialMethodInfo}——模组按 {@code IInjectionPointContext} 判型/取方法时，
 * 这一条链的类头就是判据。
 */
public class AnnotatedMethodInfo implements IInjectionPointContext {

    private final IMixinContext context;

    protected final MethodNode method;

    protected final AnnotationNode annotation;

    private final java.util.List<String> messages = new java.util.ArrayList<>();

    public AnnotatedMethodInfo(IMixinContext context, MethodNode method, AnnotationNode annotation) {
        this.context = context;
        this.method = method;
        this.annotation = annotation;
    }

    /** 上游: 把引用按当前 mixin 的 refmap 重映射。 */
    @Override
    public String remap(String reference) {
        return this.context.getReferenceMapper().remap(reference);
    }

    /** 上游: 外层选择器上下文。这一层没有，恒 {@code null}。 */
    @Override
    public ISelectorContext getParent() {
        return null;
    }

    @Override
    public final IMixinContext getMixin() {
        return this.context;
    }

    @Override
    public final MethodNode getMethod() {
        return this.method;
    }

    /** 上游: 被注解的方法名。 */
    public String getMethodName() {
        return this.method.name;
    }

    @Override
    public AnnotationNode getAnnotationNode() {
        return this.annotation;
    }

    /** 上游: 注解的句柄形态。 */
    @Override
    public final IAnnotationHandle getAnnotation() {
        return org.spongepowered.asm.util.asm.AnnotationHandle.of(this.annotation);
    }

    /** 上游: 选择器注解。这一层没有，恒 {@code null}。 */
    @Override
    public IAnnotationHandle getSelectorAnnotation() {
        return null;
    }

    /** 上游: 选择器坐标。这一层没有，恒 {@code null}。 */
    @Override
    public String getSelectorCoordinate(boolean leaf) {
        return null;
    }

    @Override
    public void addMessage(String format, Object... args) {
        this.messages.add(String.format(format, args));
    }

    /** 上游: 收下的诊断拼成一段（换行分隔）。 */
    protected String getMessages() {
        return String.join(System.lineSeparator(), this.messages);
    }
}
