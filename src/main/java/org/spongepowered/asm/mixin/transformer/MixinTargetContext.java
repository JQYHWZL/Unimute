package org.spongepowered.asm.mixin.transformer;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.injection.struct.Target;
import org.spongepowered.asm.mixin.refmap.IMixinContext;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.MixinTargetContext} 声明面
 * （语料 422 处引用、31 个制品）。
 *
 * <p>它是「一个 mixin 正在处理一个目标类」这件事的上下文，注入器通过
 * {@code InjectionInfo#getContext()} 拿到它，再问「我的目标类是哪个、这个 {@code MethodNode} 对应哪个写入目标」。
 *
 * <p><b>已声明（对上游）</b>：{@code getMixin}、{@code getTarget}、{@code getTargetClassNode}、
 * {@code getTargetMethod}:仅这四个是语料引用过的。<b>未声明</b>：{@code getClassNode}、{@code remap}、
 * {@code findMethod}、{@code getMethods} 等——要我们的重映射与目标解析语义，属注入层。
 *
 * <p><b>语义未实现</b>：全部成员抛 {@link UnsupportedOperationException}。这套上下文的上游实现与
 * mixin 的变换管线绑死，我们用 IR 那一套；在这里造第二份会静默分叉。
 */
public class MixinTargetContext extends ClassContext implements IMixinContext {

    public MixinTargetContext() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext 的构造："
                + "上游这个类由 mixin 变换管线创建，我们的注入引擎用自己的 IR");
    }

    @Override
    public IMixinInfo getMixin() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getMixin：见类注释");
    }

    @Override
    public TargetClassContext getTarget() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getTarget：见类注释");
    }

    @Override
    public String getClassRef() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getClassRef：见类注释");
    }

    @Override
    public String getTargetClassRef() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getTargetClassRef：见类注释");
    }

    /** 上游: 该 mixin 类在我们索引里的结构。未实现（见类注释：由 mixin 变换管线创建）。 */
    @Override
    public ClassInfo getClassInfo() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getClassInfo：见类注释");
    }

    public String getClassName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getClassName：见类注释");
    }

    /** 上游: 与本运行时唯一的那张扩展登记表是同一张（这一条是真实现，不抛）。 */
    @Override
    public org.spongepowered.asm.mixin.transformer.ext.Extensions getExtensions() {
        return org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer.get().registry();
    }

    @Override
    public org.spongepowered.asm.mixin.refmap.IReferenceMapper getReferenceMapper() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getReferenceMapper：见类注释");
    }

    @Override
    public int getPriority() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getPriority：见类注释");
    }

    /**
     * 上游 {@code MixinTargetContext#getOption(Option)}：转问当前环境的开关缓存。
     *
     * <p>为什么不在本类另读系统属性：开关在环境建立那一刻就定下来了（见 {@code MixinEnvironment#options}），
     * 两处各读一次会出现「注入器看到开着、宿主看到关着」，而这正是模组最难查的一类不一致。
     */
    @Override
    public boolean getOption(org.spongepowered.asm.mixin.MixinEnvironment.Option option) {
        return org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().getOption(option);
    }

    @Override
    public ClassNode getClassNode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getClassNode：见类注释");
    }

    /** 上游: 目标类的结构索引。 */
    public ClassNode getTargetClassNode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getTargetClassNode：见类注释");
    }

    /** 上游: 这个 {@code MethodNode} 对应的写入目标。 */
    public Target getTargetMethod(MethodNode method) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getTargetMethod：见类注释");
    }

    /**
     * 上游: 这个上下文是否开启了某个 {@code MixinEnvironment.Option}（{@code IMixinContext} 的契约成员）。
     *
     * <p>上游由 mixin 的配置阶段机决定；我们没有那套读取面，返回 {@code false} 会让模组以为开关全部关闭、
     * 静默走错分支，因此带码抛（见类注释：全部成员抛）。
     */
    @Override
    public boolean getOption(org.spongepowered.asm.mixin.MixinEnvironment.Option option) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MixinTargetContext#getOption：见类注释");
    }
}
