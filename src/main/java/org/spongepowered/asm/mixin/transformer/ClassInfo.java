package org.spongepowered.asm.mixin.transformer;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.ClassInfo} 类型身份。
 *
 * <p>上游这个类是一整套「目标类的继承链 + 成员表 + mixin 归属」的索引（语料 30 个制品引用它，
 * 但绝大多数只是把 {@link #getName()} / 成员查找当查询用）。我们的注入引擎（{@code dev.unimute.inject/**}）
 * 自己的类表承担同一职责，不复刻上游这套结构，所以这里只作答**类型身份**：
 * 构造即抛 {@link UnsupportedOperationException}，成员调用同样抛——模组拿到的是明确的能力缺口，
 * 而不是一个字段全空的假索引。
 */
public class ClassInfo {

    public ClassInfo() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo："
                + "上游这个类是 mixin 引擎的类索引，我们的注入引擎用自己的类表（dev.unimute.inject/**），不复刻它");
    }

    /** 上游: 类的内部名。未实现（见类注释）。 */
    public String getName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#getName：见类注释");
    }

    /** 上游: 父类名。未实现（见类注释）。 */
    public String getSuperName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#getSuperName：见类注释");
    }

    /** 上游: 这个类是不是接口。未实现（见类注释）。 */
    public boolean isInterface() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#isInterface：见类注释");
    }

    /** 上游: 这个类是不是 mixin。未实现（见类注释）。 */
    public boolean isMixin() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#isMixin：见类注释");
    }

    /**
     * 上游: 按内部名从静态缓存里取一个 {@code ClassInfo}（{@code fromCache(String)}）。
     *
     * <p>上游这张缓存由 <b>mixin 变换管线</b>在解析目标类时填充；我们没有那套管线（自己的类表在
     * {@code dev.unimute.inject/**}），所以没有可取的缓存项。取不到时上游返回 {@code null}——
     * 但这里是<b>能力缺口</b>而不是「这个类不在表里」，返回 {@code null} 会让调用方以为缓存查空、静默走缺省分支，
     * 因此带码抛。
     */
    public static ClassInfo fromCache(String className) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#fromCache：缓存由上游 mixin 变换管线填充，我们的注入引擎不复刻它（见类注释）");
    }

    /** 上游: 已应用到这个类上的 mixin 集合。未实现（见类注释与 {@link #fromCache}）。 */
    public java.util.Set<String> getAppliedMixins() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#getAppliedMixins：mixin 归属表属于上游变换管线（见类注释）");
    }

    /**
     * 上游: 这个类的二进制名（点分，例如 {@code com.example.Foo}，与 {@link #getName()} 的内部名相对）。
     * 未实现（见类注释）。
     */
    public String getClassName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ClassInfo#getClassName：见类注释");
    }
}
