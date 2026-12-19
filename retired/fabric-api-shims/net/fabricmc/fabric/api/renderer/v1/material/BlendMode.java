package net.fabricmc.fabric.api.renderer.v1.material;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/material/BlendMode
 *
 * <p>混合模式（上游同名枚举）：每个常量带一条原版渲染层（{@code class_1921}）。
 *
 * <h2>取值依据（不是猜的）</h2>
 * <p>上游源码里五个常量分别是 {@code DEFAULT(null)}、{@code SOLID(RenderLayer.getSolid())}、
 * {@code CUTOUT_MIPPED(...getCutoutMipped())}、{@code CUTOUT(...getCutout())}、{@code TRANSLUCENT(...getTranslucent())}。
 * 这些 getter 在我们的映射表里没有 yarn→intermediary 的对应（表是 mojmap→intermediary），所以**不按 getter 名硬猜**，
 * 改用 mojmap 表里查得到的那四个 static 访问器（yarn 的 {@code getSolid()} = mojmap 的 {@code solid()}）：
 * <ul>
 *   <li>{@code solid()} → {@code class_1921.method_23577}</li>
 *   <li>{@code cutoutMipped()} → {@code class_1921.method_23579}</li>
 *   <li>{@code cutout()} → {@code class_1921.method_23581}</li>
 *   <li>{@code translucent()} → {@code class_1921.method_23583}</li>
 * </ul>
 * 依据是 {@code libs/maps/mojmap-intermediary-a577a487.tiny} 的 {@code c net/minecraft/client/renderer/RenderType net/minecraft/class_1921}
 * 段下这四行原文（`	m	()Lnet/minecraft/client/renderer/RenderType;	solid	method_23577` 等），
 * 与上游 {@code BlendMode.class} 常量池里实际调用的四个 {@code method_2357x/2358x} **逐个对得上**。
 * （那几个常量字段是 {@code private}，直接取字段编译不过——先试过，编译器按行点名拒绝。）
 *
 * <p>逐成员：五个常量 + {@link #blockRenderLayer} 字段 + {@link #fromRenderLayer(net.minecraft.class_1921)} 全部实现
 * （{@code fromRenderLayer} 照上游原文按**引用相等**逐条比，比不到返回 {@code DEFAULT}）。
 */
public enum BlendMode {

    DEFAULT(null),

    SOLID(net.minecraft.class_1921.method_23577()),

    CUTOUT_MIPPED(net.minecraft.class_1921.method_23579()),

    CUTOUT(net.minecraft.class_1921.method_23581()),

    TRANSLUCENT(net.minecraft.class_1921.method_23583());

    public final net.minecraft.class_1921 blockRenderLayer;

    BlendMode(net.minecraft.class_1921 blockRenderLayer) {
        this.blockRenderLayer = blockRenderLayer;
    }

    public static BlendMode fromRenderLayer(net.minecraft.class_1921 renderLayer) {
        if (renderLayer == net.minecraft.class_1921.method_23577()) {
            return SOLID;
        } else if (renderLayer == net.minecraft.class_1921.method_23579()) {
            return CUTOUT_MIPPED;
        } else if (renderLayer == net.minecraft.class_1921.method_23581()) {
            return CUTOUT;
        } else if (renderLayer == net.minecraft.class_1921.method_23583()) {
            return TRANSLUCENT;
        } else {
            return DEFAULT;
        }
    }
}
