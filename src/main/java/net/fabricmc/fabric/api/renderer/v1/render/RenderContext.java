package net.fabricmc.fabric.api.renderer.v1.render;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/render/RenderContext
 *
 * <p>方块/物品模型渲染时的上下文（上游同名接口）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@code getEmitter()}、{@code popTransform()}、{@code pushTransform(QuadTransform)}、
 *       {@code bakedModelConsumer()}：只有声明（上游 abstract）。</li>
 *   <li>四个 default（{@code fallbackConsumer}、{@code hasTransform}、{@code isFaceCulled}、
 *       {@code itemTransformationMode}、{@code meshConsumer}）：**不实现**，全部带码抛——
 *       它们的方法体读原版状态（{@code class_2350} 方向、{@code class_811} 变换模式、物品栈的 glint 判定），
 *       属于渲染管线内部；返回 {@code false}/{@code null} 会被调用方当成「渲染器说这个面不用剔除」。</li>
 * </ul>
 */
public interface RenderContext {

    QuadEmitter getEmitter();

    boolean hasTransform();

    boolean isFaceCulled(net.minecraft.class_2350 face);

    net.minecraft.class_811 itemTransformationMode();

    void pushTransform(QuadTransform transform);

    void popTransform();

    BakedModelConsumer bakedModelConsumer();

    default Consumer<Mesh> fallbackConsumer() {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "render.RenderContext#fallbackConsumer()", "退回「逐 quad 交给原版渲染」的消费者（渲染管线）");
    }

    default Consumer<Mesh> meshConsumer() {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "render.RenderContext#meshConsumer()", "把 Mesh 逐条交给 emitter 的消费者（渲染管线）");
    }

    /** 四边形变换（上游同名嵌套接口）。 */
    interface QuadTransform {
        boolean transform(QuadView quad);
    }

    /** 原版模型消费回调（上游同名嵌套接口）。 */
    interface BakedModelConsumer {
        void accept(net.minecraft.class_1087 model);

        default void accept(net.minecraft.class_1087 model, net.minecraft.class_2680 state) {
            accept(model);
        }
    }
}
