package org.spongepowered.asm.mixin.transformer.ext.extensions;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * 上游 Mixin 0.8.5 的 {@code ...ext.extensions.ExtensionCheckClass}：合并后跑一遍字节码校验的扩展。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public class ExtensionCheckClass implements IExtension {
 *   public ExtensionCheckClass();
 *   public boolean checkActive(MixinEnvironment);
 *   public void preApply(ITargetClassContext);
 *   public void postApply(ITargetClassContext);
 *   public void export(MixinEnvironment, String, boolean, ClassNode);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #checkActive} —— 恒答 {@code false}。这是**事实**：本宿主不做
 * Mixin 的「合并后再校验」这一层（我们的字节校验在注入层
 * {@code dev.unimute.inject.verify.ByteVerifier}，是另一条路径）。上游对「没有校验器可用」同样答 false。
 *
 * <p><b>没实现</b>：{@code preApply}/{@code postApply}/{@code export} —— 它们在被调用时按上游会**真的**去
 * 校验并可能抛 {@code InvalidClassException}。这里抛 {@link UnsupportedOperationException}，
 * 而不是写空体：空体会让「校验被跳过」看起来像「校验通过了」。
 */
public class ExtensionCheckClass implements IExtension {

    @Override
    public boolean checkActive(MixinEnvironment environment) {
        return false;
    }

    /**
     * @throws UnsupportedOperationException 恒抛：校验在注入层（见类注释）
     */
    @Override
    public void preApply(ITargetClassContext context) {
        throw unsupported();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：校验在注入层（见类注释）
     */
    @Override
    public void postApply(ITargetClassContext context) {
        throw unsupported();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：校验在注入层（见类注释）
     */
    @Override
    public boolean export(MixinEnvironment environment, String name, boolean force, ClassNode classNode) {
        throw unsupported();
    }

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException(
                "org.spongepowered.asm.mixin.transformer.ext.extensions.ExtensionCheckClass: 合并后校验在本加载器"
                        + "的注入层（dev.unimute.inject.verify.ByteVerifier），本扩展不可用；"
                        + "checkActive 恒答 false 表示它不会被启用");
    }
}
