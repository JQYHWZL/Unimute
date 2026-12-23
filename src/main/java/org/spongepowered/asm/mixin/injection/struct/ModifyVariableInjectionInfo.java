package org.spongepowered.asm.mixin.injection.struct;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;

/**
 * 上游 Mixin 0.8.5 的 {@code ModifyVariableInjectionInfo}（{@code @ModifyVariable} 的注入信息载体）。
 *
 * <p>语料里是类型引用；形状按 {@code javap} 原文，构造器原样转给 {@link InjectionInfo}。
 * 上游覆盖的 {@code parseInjector}/{@code getDescription} 不声明（理由同 {@code ModifyArgInjectionInfo}）。
 */
public class ModifyVariableInjectionInfo extends InjectionInfo {

    public ModifyVariableInjectionInfo(MixinTargetContext mixin, MethodNode method, AnnotationNode annotation) {
        super(mixin, method, annotation);
    }
}
