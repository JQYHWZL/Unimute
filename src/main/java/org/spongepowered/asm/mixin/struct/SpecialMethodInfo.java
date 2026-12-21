package org.spongepowered.asm.mixin.struct;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.struct.SpecialMethodInfo}：
 * 一条「特殊方法注解」（{@code @Inject}/{@code @Redirect}/…）的上下文，{@code InjectionInfo} 的直接父类。
 *
 * <p>上游 {@code javap -p} 原文（0.8.5）：{@code public class SpecialMethodInfo extends
 * AnnotatedMethodInfo}，四个字段（{@code annotationType} / {@code classNode} / {@code methodName} /
 * {@code mixin}）与三条方法（{@code getClassNode}/{@code getClassInfo} 为 {@code final}，
 * {@code getMethodName} 续自父类）。
 *
 * <p>为什么必须存在：上游 {@code InjectionInfo extends SpecialMethodInfo}。模组若按
 * {@code SpecialMethodInfo} 判型（注入器作者常这么做），少了这一层 {@code instanceof} 就落空；
 * 而 {@code InjectionInfo} 自己的 {@code getClassNode}/{@code getClassInfo} 在上游是**从这里继承的**
 * （{@code final}），所以子类里也不能重复声明。
 *
 * <p>本仓的 {@code MixinTargetContext} 是类型身份（构造即抛），所以这两个取值在运行期仍会带码抛；
 * 它们声明在这里而不是子类里，是为了让类头与上游一致，而不是为了给假值。
 */
public class SpecialMethodInfo extends AnnotatedMethodInfo {

    /** 注入器类型（{@code @Inject} 这一族的注解描述符）。 */
    protected final String annotationType;

    /**
     * 注解所在 mixin 类的方法体视图。
     *
     * <p>上游在构造器里就把它定下来；我们的 {@code MixinTargetContext} 是类型身份（取值即抛），
     * 构造期就去问会把「注入器构造未实现」这条更准确的原因盖掉，所以这里留 {@code null}，
     * 由 {@link #getClassNode()} 在真正被问到时转向 mixin（那里会给出带码的说明）。
     */
    protected final ClassNode classNode;

    /** 被注解的方法名。 */
    protected final String methodName;

    /** 所属 mixin 的变换上下文。 */
    protected final MixinTargetContext mixin;

    public SpecialMethodInfo(MixinTargetContext mixin, MethodNode method, AnnotationNode annotation) {
        this(mixin, method, annotation, method == null ? null : method.name);
    }

    protected SpecialMethodInfo(MixinTargetContext mixin, MethodNode method, AnnotationNode annotation, String methodName) {
        super(mixin, method, annotation);
        this.mixin = mixin;
        this.classNode = null;
        this.methodName = methodName;
        this.annotationType = annotation == null ? null : annotation.desc;
    }

    /** 上游: 注解所在类的方法体视图（{@code final}，与上游一致）。 */
    public final ClassNode getClassNode() {
        return this.mixin == null ? null : this.mixin.getClassNode();
    }

    /** 上游: 该类在我们索引里的结构（{@code final}，与上游一致）。 */
    public final ClassInfo getClassInfo() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                + "unimute 垫片未实现 SpecialMethodInfo#getClassInfo：类结构索引在注入引擎（dev.unimute.inject/**），"
                + "本垫片只作答声明面");
    }

    /** 上游: 被注解的方法名。 */
    @Override
    public String getMethodName() {
        return this.methodName;
    }
}
