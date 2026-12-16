package net.fabricmc.fabric.api.renderer.v1.mesh;

/**
 * 与 {@link IndigoCapabilities} 同一出口的公开入口（{@code material} 包要用，包内可见不够）。
 *
 * <p>两个名字并存只因包边界：{@code api/renderer/v1/mesh} 内部走包内捷径，{@code api/renderer/v1/material}
 * 的成员走这里；**两者是同一个实现**，不许各写一份文案（报表按码聚合时两份文案对不上）。
 */
public final class IndigoCapability {

    private IndigoCapability() {
    }

    public static UnsupportedOperationException unimplemented(String member, String capability) {
        return IndigoCapabilities.unimplemented(member, capability);
    }
}
