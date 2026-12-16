package net.fabricmc.fabric.api.renderer.v1;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/RendererAccess
 *
 * <p>渲染器登记与访问（上游同名接口）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@code INSTANCE}：**实现**，但答案不是渲染器——它是一个「没有渲染器」的实现：
 *       {@link #hasRenderer()} 答 {@code false}（这是事实：我们从未登记过渲染器），
 *       {@link #registerRenderer(Renderer)} 与 {@link #getRenderer()} 带码拒绝。</li>
 *   <li>{@link #registerRenderer(Renderer)}：上游允许渲染器模组登记一台。我们**没有渲染管线可以接受它**，
 *       所以抛缺口码而不是假装收下——假装收下会让那个模组以为自己的渲染器生效，然后所有四边形都没有人画。</li>
 *   <li>{@link #getRenderer()}：上游在「没有登记」时返回 {@code null}；我们抛缺口码，因为调用方紧接着就会用它画东西，
 *       返回 {@code null} 只会把失败推迟一行。**{@code hasRenderer()} 仍然诚实地答 {@code false}**，
 *       所以按上游写法先判 {@code hasRenderer()} 的模组走的是正确的分支。</li>
 * </ul>
 */
public interface RendererAccess {

    RendererAccess INSTANCE = new RendererAccess() {
        @Override
        public void registerRenderer(Renderer plugin) {
            throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                    "RendererAccess#registerRenderer(Renderer)", "接受并驱动一台渲染器（Indigo 渲染管线）");
        }

        @Override
        public Renderer getRenderer() {
            throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                    "RendererAccess#getRenderer()", "取回已登记的渲染器（我们从未登记过）");
        }

        @Override
        public boolean hasRenderer() {
            return false;
        }
    };

    void registerRenderer(Renderer plugin);

    Renderer getRenderer();

    boolean hasRenderer();
}
