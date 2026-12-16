package dev.unimute.host.shims;

/**
 * Indigo 这一族垫片的**唯一缺口出口**（放在我们自己的包里，不占上游命名空间）。
 *
 * <p>为什么不在 `net/fabricmc/**` 下：那个命名空间里只允许出现上游真有的类与成员，多一个就是 `EXTRA`，
 * 垫片面闸门会抓（CREW §9）。我们自己的码一律放 `dev/unimute/**`，由垫片里的 default 方法调过来。
 */
public final class IndigoCapabilities {

    private IndigoCapabilities() {
    }

    /** 带码拒绝：缺口码 + 具名的成员 + 缺的能力。 */
    public static UnsupportedOperationException unimplemented(String member, String capability) {
        dev.unimute.host.RegistryBridge.shimMemberUnimplemented(
                "fabric-api", "net.fabricmc.fabric.api.renderer.v1." + member, capability);
        return new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " net.fabricmc.fabric.api.renderer.v1." + member + " 需要「" + capability
                        + "」，宿主没有：Indigo 渲染管线没有实现（只有 API 面，没有 impl 面）。"
                        + "这不是模组的问题——按 tools/classgate/shims/fabric/indigo/DECISION.md 的处置 2，"
                        + "impl 面一律不建，遇到就以本条带码拒绝。");
    }
}
