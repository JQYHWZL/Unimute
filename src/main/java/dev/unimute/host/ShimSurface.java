package dev.unimute.host;

/**
 * 垫片源码里「只有声明、没有语义」的静态字段的取值出口。
 *
 * <p>接口字段隐式 {@code public static final}，Java 要求带初始化器；generator（{@code tools/shim-gen}）
 * 在拿不到上游 {@code ConstantValue} 时不写默认值——那是假值，模组会按它分支——改调这里，
 * 接口初始化期即带 {@link HostFailure#SHIM_MEMBER_UNIMPLEMENTED} 抛出。
 */
public final class ShimSurface {

    private ShimSurface() {
    }

    /** 由 shim-gen 生成、语义未实现的静态字段：带码拒绝，不返回任何替代值。 */
    public static <T> T unsupported(String member) {
        throw new UnsupportedOperationException(HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本静态字段由 shim-gen 生成、语义未实现（接口初始化期取不到上游的常量值）" + member);
    }
}
