package net.fabricmc.fabric.api.renderer.v1.model;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/model/FabricBakedModel
 *
 * <p>增强型烘焙模型（上游同名接口）。上游把它「注入」进原版 {@code class_1087}，所以在我们这里它是**独立接口**——
 * 我们的 {@code class_1087} 是原版那份，没有这两个方法。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #isVanillaAdapter()}：**实现**，上游 default 返回 {@code true}（「走原版 getQuads 那条路」）。</li>
 *   <li>{@link #emitBlockQuads} / {@link #emitItemQuads}：**不实现**，抛缺口码——上游 default 走
 *       {@code net.fabricmc.fabric.impl.renderer.VanillaModelEncoder}（把原版模型的四边形编码进 {@link RenderContext}），
 *       那是渲染管线实现，我们没有。</li>
 * </ul>
 */
public interface FabricBakedModel {

    default boolean isVanillaAdapter() {
        return true;
    }

    default void emitBlockQuads(net.minecraft.class_1920 blockView, net.minecraft.class_2680 state,
                                net.minecraft.class_2338 pos, Supplier<net.minecraft.class_5819> randomSupplier,
                                RenderContext context) {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "model.FabricBakedModel#emitBlockQuads(...)",
                "把原版模型编码成四边形（上游走 VanillaModelEncoder，属 Indigo 渲染管线）");
    }

    default void emitItemQuads(net.minecraft.class_1799 stack, Supplier<net.minecraft.class_5819> randomSupplier,
                               RenderContext context) {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "model.FabricBakedModel#emitItemQuads(...)",
                "把原版物品模型编码成四边形（上游走 VanillaModelEncoder，属 Indigo 渲染管线）");
    }
}
