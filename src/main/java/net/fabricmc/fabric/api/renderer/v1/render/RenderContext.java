package net.fabricmc.fabric.api.renderer.v1.render;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/render/RenderContext
 *
 * <p>方块/物品模型渲染时的上下文（上游同名接口）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@code getEmitter()}、{@code popTransform()}、{@code pushTransform(QuadTransform)}、
 *       {@code bakedModelConsumer()}：只有声明（上游 abstract）。</li>
 *   <li>{@code fallbackConsumer}、{@code meshConsumer}：上游是 default，但它们的体是渲染管线内部
 *       （把 Mesh 逐条交给 emitter / 退回原版渲染），我们不带这条管线，所以**带码抛**
 *       （{@code IndigoCapabilities.unimplemented}）——返回空消费者会让调用方以为「已经画过了」。</li>
 *   <li>{@code hasTransform}、{@code isFaceCulled}、{@code itemTransformationMode}：上游 default，
 *       体是平凡常量（{@code true} / {@code false} / {@code class_811.field_4315}），
 *       逐条照抄（2026-12-17 按上游字节码改回，此前误写成 abstract）。</li>
 * </ul>
 */
public interface RenderContext {

    QuadEmitter getEmitter();

    default boolean hasTransform() {
        return true;
    }

    default boolean isFaceCulled(net.minecraft.class_2350 face) {
        return false;
    }

    default net.minecraft.class_811 itemTransformationMode() {
        return net.minecraft.class_811.field_4315;
    }

    void pushTransform(QuadTransform transform);

    void popTransform();

    BakedModelConsumer bakedModelConsumer();

    default Consumer<Mesh> fallbackConsumer() {
        throw dev.unimute.host.shims.IndigoCapabilities.unimplemented(
                "render.RenderContext#fallbackConsumer()", "退回「逐 quad 交给原版渲染」的消费者（渲染管线）");
    }

    default Consumer<Mesh> meshConsumer() {
        throw dev.unimute.host.shims.IndigoCapabilities.unimplemented(
                "render.RenderContext#meshConsumer()", "把 Mesh 逐条交给 emitter 的消费者（渲染管线）");
    }

    /** 四边形变换（上游同名嵌套接口）。 */
    interface QuadTransform {
        boolean transform(net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView quad);
    }

    /** 原版模型消费回调（上游同名嵌套接口）。 */
    interface BakedModelConsumer {
        void accept(net.minecraft.class_1087 model);

        default void accept(net.minecraft.class_1087 model, net.minecraft.class_2680 state) {
            accept(model);
        }
    }
}
