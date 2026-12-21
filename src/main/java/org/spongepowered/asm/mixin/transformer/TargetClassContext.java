package org.spongepowered.asm.mixin.transformer;

import org.objectweb.asm.tree.ClassNode;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.TargetClassContext}
 * 的**类型身份**（成员未实现）。
 *
 * <p>为什么只给类型：它是 {@code MixinTargetContext#getTarget()} 与 {@code IMixinContext#getTarget()}
 * 的返回类型，模组要拿到它才能继续问「目标类的结构」。上游这个类有三十余个成员（{@code findMethod}、
 * {@code addMixin}、{@code getMethods}、{@code process}…），全部依赖 mixin 的变换管线；我们的注入引擎
 * 用自己的 IR，不复刻这套上下文，所以这里只声明构造即抛的类型身份——模组真去调成员会得到
 * {@code NoSuchMethodError}（链接期），不是编出来的假值。
 */
public class TargetClassContext extends ClassContext implements org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext {

    public TargetClassContext() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 TargetClassContext："
                + "上游这个类是 mixin 变换管线的上下文，我们的注入引擎用自己的 IR，不复刻它");
    }

    /** 上游: 目标类的结构索引。未实现（见类注释）。 */
    @Override
    public ClassNode getClassNode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 TargetClassContext#getClassNode：见类注释");
    }

    /**
     * 上游: 目标类的结构索引（{@code ITargetClassContext#getClassInfo}）。
     *
     * <p>本类连实例都造不出来（构造器即抛），这个方法在运行期不可达；它仍然声明，是因为
     * {@code ITargetClassContext} 要求它，而模组会把本类实例强转成那个接口再调它。
     */
    @Override
    public org.spongepowered.asm.mixin.transformer.ClassInfo getClassInfo() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 TargetClassContext#getClassInfo：见类注释");
    }

    /** 上游: 目标类的内部名。未实现（见类注释）。 */
    public String getClassRef() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 TargetClassContext#getClassRef：见类注释");
    }
}
