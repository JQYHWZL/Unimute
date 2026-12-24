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
 *  *     public static class ValidationFailedException extends org.spongepowered.asm.mixin.throwables.MixinException {

 *         ValidationFailedException(java.lang.String a0, java.lang.Throwable a1) {
 *             super((java.lang.String) null);
 *             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.transformer.ext.extensions.ExtensionCheckClass$ValidationFailedException member=<init>(Ljava/lang/String;Ljava/lang/Throwable;)V capability=generable_with_stub");
 *         }

 *         ValidationFailedException(java.lang.String a0) {
 *             super((java.lang.String) null);
 *             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.transformer.ext.extensions.ExtensionCheckClass$ValidationFailedException member=<init>(Ljava/lang/String;)V capability=generable_with_stub");
 *         }

 *         ValidationFailedException(java.lang.Throwable a0) {
 *             super((java.lang.String) null);
 *             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.transformer.ext.extensions.ExtensionCheckClass$ValidationFailedException member=<init>(Ljava/lang/Throwable;)V capability=generable_with_stub");
 *         }
 *     }
}
 * </pre>
 *
 * <p><b>实现了</b>：{@link #checkActive} —— 恒答 {@code false}，**并记一行缺口**
 * （{@code SHIM_MEMBER_UNIMPLEMENTED}）。这是事实：本宿主不做 Mixin 的「合并后再校验」这一层
 * （我们的字节校验在注入层 {@code dev.unimute.inject.verify.ByteVerifier}，是另一条路径）。
 * 上游对「没有校验器可用」同样答 false，但「未启用」这个答案本身分不清「不需要」与「我们没做」，
 * 所以它必须伴随一条可数记录。
 *
 * <p><b>没实现</b>：{@code preApply}/{@code postApply}/{@code export} —— 它们在被调用时按上游会**真的**去
 * 校验并可能抛 {@code InvalidClassException}。这里抛 {@link UnsupportedOperationException}，
 * 而不是写空体：空体会让「校验被跳过」看起来像「校验通过了」。
 */
public class ExtensionCheckClass implements IExtension {

    /**
     * 上游: 「这个扩展在这一轮里要不要跑」。本宿主答 {@code false}——这一层校验确实没启用。
     *
     * <p>但 {@code false} 单独看是一句**看不清的话**：它既可能是「不需要」，也可能是「我们没做」。
     * 事实是后者（校验在注入层 {@code dev.unimute.inject.verify.ByteVerifier}，不走 mixin 的扩展链），
     * 而 {@code false} 会让下面三条带码抛**永远走不到**——缺口就被藏在这一句「未启用」后面。
     * 所以这里每次答 {@code false} 都记一行缺口（同一成员一次启动一行），玩家在启动摘要里能看到它。
     */
    @Override
    public boolean checkActive(MixinEnvironment environment) {
        dev.unimute.host.RegistryBridge.shimCapabilityAbsent("mixin",
                "ExtensionCheckClass#checkActive", "mixin 合并后的字节码校验扩展链（本宿主在注入层校验）");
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
