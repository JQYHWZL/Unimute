package org.spongepowered.asm.mixin.injection.points;

import java.util.Collection;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.InsnList;
import org.spongepowered.asm.mixin.injection.InjectionPoint;
import org.spongepowered.asm.mixin.injection.struct.InjectionPointData;
import org.spongepowered.asm.mixin.refmap.IMixinContext;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.points.BeforeConstant}：
 * 「常量出现之前」这类注入点（{@code @At("CONSTANT")} 的落地实现之一）。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public class BeforeConstant extends org.spongepowered.asm.mixin.injection.InjectionPoint {
 *   public BeforeConstant(IMixinContext, AnnotationNode, String);
 *   public BeforeConstant(InjectionPointData);
 *   public boolean find(String, InsnList, Collection&lt;AbstractInsnNode&gt;);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个构造器，把「属于哪个 slice / 哪种 specifier」转给父类 {@link InjectionPoint}。
 * 一处与上游的差别写在这里：上游的构造器签名是 {@code (IMixinContext, AnnotationNode, String)} 与
 * {@code (InjectionPointData)}，而我们仓里的 {@code InjectionPoint} 只有
 * {@code (String slice, Specifier, String id)} 这一条 —— 所以前者忽略 mixin/annotation（它们只用于
 * 「报错时点名是谁声明的」），后者从 {@code data} 取选择器原文。
 *
 * <p><b>没实现</b>：{@link #find} —— 常量匹配（杂凑/序号/`@Constant` 限定）在本加载器的注入层
 * （{@code dev.unimute.inject} 的常量匹配器）。这里**抛 {@link UnsupportedOperationException}**：
 * 返回 {@code false} 会被当成「这个注入点一个都没匹配到」，那正是「静默少做」。
 */
public class BeforeConstant extends InjectionPoint {

    public BeforeConstant(IMixinContext mixin, AnnotationNode annotation, String id) {
        super(null, InjectionPoint.Specifier.DEFAULT, id);
    }

    public BeforeConstant(InjectionPointData data) {
        super(null, InjectionPoint.Specifier.DEFAULT, data.getId());
    }

    /**
     * @throws UnsupportedOperationException 恒抛：常量匹配在注入层（见类注释）
     */
    public boolean find(String desc, InsnList instructions, Collection<AbstractInsnNode> nodes) {
        throw new UnsupportedOperationException(
                "org.spongepowered.asm.mixin.injection.points.BeforeConstant: 常量匹配在本加载器的注入层"
                        + "（dev.unimute.inject 的常量匹配器），find(...) 在此不可用");
    }
}
