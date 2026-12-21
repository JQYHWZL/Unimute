package org.spongepowered.asm.mixin.transformer;

import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.struct.MemberRef;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.ClassContext}：
 * 「一个正在被变换的类」的上下文基类，{@code TargetClassContext} 与 {@code MixinTargetContext} 的父类。
 *
 * <p>上游 {@code javap -p} 原文（0.8.5）：{@code abstract class ClassContext}（包私有、{@code abstract|super}），
 * 三个包私有抽象取值（{@code getClassRef}/{@code getClassNode}/{@code getClassInfo}）与三个包私有的
 * 「方法升级」工具（{@code addUpgradedMethod}/{@code upgradeMethods}/{@code upgradeMethodRef}）。
 *
 * <p><b>已实现</b>：三个抽象取值由子类给；{@code addUpgradedMethod} 记进升级集。
 * <b>未实现、调用即抛</b>：{@code upgradeMethods}/{@code upgradeMethodRef}——那是「把被 mixin 升级过的方法
 * 改写成升级后的字节」这一步，在我们的注入引擎（{@code dev.unimute.inject/**}）里做。
 */
abstract class ClassContext {

    /**
     * 被升级过的方法（上游存 {@code ClassInfo$Method}；我们的索引里没有那个内部类型，
     * 所以存方法节点本身——同一个集合的用途一致：{@code upgradeMethods} 要逐条重写）。
     */
    private final Set<MethodNode> upgradedMethods = new java.util.LinkedHashSet<>();

    ClassContext() {
    }

    abstract String getClassRef();

    abstract ClassNode getClassNode();

    abstract ClassInfo getClassInfo();

    /** 上游: 记下一条被升级过的方法（供 {@code upgradeMethods} 统一改写）。 */
    void addUpgradedMethod(MethodNode method) {
        this.upgradedMethods.add(method);
    }

    /** 诊断入口：当前记下的升级方法条数。 */
    int upgradedMethodCount() {
        return this.upgradedMethods.size();
    }

    /** 上游: 把升级集里的方法逐条重写。未实现，见类注释。 */
    protected void upgradeMethods() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                + "unimute 垫片未实现 ClassContext#upgradeMethods：方法升级改写属注入引擎（dev.unimute.inject/**）");
    }

    /** 上游: 重写一条方法引用。未实现，见类注释。 */
    protected void upgradeMethodRef(MethodNode containingMethod, MemberRef methodRef) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                + "unimute 垫片未实现 ClassContext#upgradeMethodRef：见类注释");
    }
}
