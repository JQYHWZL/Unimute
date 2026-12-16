package dev.unimute.host.shims;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;

/**
 * `RendererAccess.INSTANCE` 的实现体（放我们自己的包里，避免在 `net/fabricmc/**` 下多出 `RendererAccess$1`）。
 *
 * <p>`hasRenderer()` 答 `false` 是事实：我们从未登记过渲染器。`registerRenderer` / `getRenderer`
 * 带码拒绝——假装收下会让那个模组以为自己的渲染器生效，然后所有四边形都没有人画。
 */
public final class RendererAccessSupport implements RendererAccess {

    public static final RendererAccessSupport INSTANCE = new RendererAccessSupport();

    private RendererAccessSupport() {
    }

    @Override
    public void registerRenderer(Renderer plugin) {
        throw IndigoCapabilities.unimplemented("RendererAccess#registerRenderer(Renderer)",
                "接受并驱动一台渲染器（Indigo 渲染管线）");
    }

    @Override
    public Renderer getRenderer() {
        throw IndigoCapabilities.unimplemented("RendererAccess#getRenderer()", "取回已登记的渲染器（我们从未登记过）");
    }

    @Override
    public boolean hasRenderer() {
        return false;
    }
}
