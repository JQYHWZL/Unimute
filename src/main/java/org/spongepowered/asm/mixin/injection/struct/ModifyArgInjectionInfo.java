package org.spongepowered.asm.mixin.injection.struct;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;

/**
 * 上游 Mixin 0.8.5 的 {@code ModifyArgInjectionInfo}（{@code @ModifyArg} 的注入信息载体）。
 *
 * <p>语料里是类型引用；形状按 {@code javap} 原文
 * （{@code public (MixinTargetContext, MethodNode, AnnotationNode)}），构造器原样转给
 * {@link InjectionInfo}。上游覆盖的 {@code parseInjector}/{@code getDescription} 不声明——
 * 注入器装配在注入层，空体会让「注入器没造出来」无声。
 */
public class ModifyArgInjectionInfo extends InjectionInfo {

    public ModifyArgInjectionInfo(MixinTargetContext mixin, MethodNode method, AnnotationNode annotation) {
        super(mixin, method, annotation);
    }
}
