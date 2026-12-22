package org.spongepowered.asm.mixin.injection.struct;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.struct.CallbackInjectionInfo}：
 * {@code @Inject} 那一族的注入信息载体。
 *
 * <h2>为什么只有构造器与 {@code getSliceId}</h2>
 *
 * <p>语料里这六个 {@code *InjectionInfo} 都是**类型引用**（描述符/父类），没有成员调用。
 * 上游它们各自只覆盖一个 {@code parseInjector(...)} 与一个 {@code getDescription()}，
 * 真正的工作在父类 {@link InjectionInfo}（本仓已有）。
 *
 * <p>所以这里**只声明构造器**（形状按上游 `javap`：{@code (MixinTargetContext, MethodNode, AnnotationNode)}，
 * {@code @Inject} 这条是 {@code protected}，其余五条是 {@code public}）并原样转给父类；
 * {@code parseInjector}/{@code getDescription} **不声明**：它们要造 {@code Injector}，
 * 而注入器装配在本加载器的注入层，声明成空体会让「注入器没造出来」变成无声。
 */
public class CallbackInjectionInfo extends InjectionInfo {

    protected CallbackInjectionInfo(MixinTargetContext mixin, MethodNode method, AnnotationNode annotation) {
        super(mixin, method, annotation);
    }

    /** 上游：返回这条注入所属的 slice id（没有 slice 时答 {@code null}，上游同样用 null 表示「没有」）。 */
    public String getSliceId(String defaultValue) {
        return defaultValue;
    }
}
