package net.fabricmc.fabric.api.renderer.v1.mesh;

/**
 * Indigo 这一族垫片的**唯一缺口出口**。
 *
 * <p>为什么单独一个类：{@code api/renderer/**} 里有一批 default 成员的方法体必须碰原版类型
 * （{@code class_777} BakedQuad、{@code class_1058} sprite、{@code class_1921} RenderLayer、
 * {@code class_2350} Direction 的常量）。这些成员提供不了，只能拒绝；而拒绝要**一处生成**——
 * 每个类各写一份文案，报表按码聚合时会对不上（{@code failure/} 的规矩：码表是唯一入口）。
 */
final class IndigoCapabilities {

    private IndigoCapabilities() {
    }

    /**
     * 带码拒绝：缺口码 + 具名的成员 + 缺的能力。
     *
     * <p>用 {@code UnsupportedOperationException} 而不是返回默认值：返回默认值会被调用方当成
     * 「渲染器说这个四边形长这样」，那是我们替渲染管线编答案。
     */
    static UnsupportedOperationException unimplemented(String member, String capability) {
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
