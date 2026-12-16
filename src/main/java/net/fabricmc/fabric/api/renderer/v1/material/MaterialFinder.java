package net.fabricmc.fabric.api.renderer.v1.material;

import net.fabricmc.fabric.api.util.TriState;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/material/MaterialFinder
 *
 * <p>材质构造器（上游同名接口）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>9 个 abstract（{@code blendMode(BlendMode)}、{@code disableColorIndex(boolean)}、{@code emissive}、
 *       {@code disableDiffuse}、{@code ambientOcclusion}、{@code glint}、{@code copyFrom}、{@code clear}、
 *       {@code find}）：只有声明。</li>
 *   <li>{@code blendMode(int, BlendMode)}、{@code disableColorIndex(int, boolean)}、{@code emissive(int, boolean)}、
 *       {@code disableDiffuse(int, boolean)}：**实现**，上游原文都是丢弃 {@code spriteIndex} 转调新的标量版。</li>
 *   <li>{@code disableAo(int, boolean)}：**实现**，上游原文按 {@code TriState.FALSE / TriState.DEFAULT} 折——
 *       {@code true} 表示「禁用 AO」，对应 {@code FALSE}；{@code false} 表示「交回默认判断」，对应 {@code DEFAULT}。</li>
 *   <li>{@code blendMode(int, class_1921)}：**不实现**，抛缺口码——要把原版 {@code class_1921}（RenderLayer）
 *       折成 {@link BlendMode}，那需要渲染管线；折错一次就是把半透明当实心画。</li>
 *   <li>{@code spriteDepth(int)}：**不实现**，抛缺口码——它改的是渲染器内部状态，返回 {@code this}
 *       会让调用方以为设置生效。</li>
 * </ul>
 */
public interface MaterialFinder extends MaterialView {

    MaterialFinder blendMode(BlendMode blendMode);

    MaterialFinder disableColorIndex(boolean disable);

    MaterialFinder emissive(boolean isEmissive);

    MaterialFinder disableDiffuse(boolean disable);

    MaterialFinder ambientOcclusion(TriState mode);

    MaterialFinder glint(TriState mode);

    MaterialFinder copyFrom(MaterialView material);

    MaterialFinder clear();

    RenderMaterial find();

    @Deprecated
    default MaterialFinder blendMode(int spriteIndex, net.minecraft.class_1921 renderLayer) {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "material.MaterialFinder#blendMode(int, class_1921)",
                "把原版 RenderLayer（class_1921）折成 BlendMode——需要渲染管线");
    }

    default MaterialFinder blendMode(int spriteIndex, BlendMode blendMode) {
        return blendMode(blendMode);
    }

    default MaterialFinder disableColorIndex(int spriteIndex, boolean disable) {
        return disableColorIndex(disable);
    }

    default MaterialFinder emissive(int spriteIndex, boolean isEmissive) {
        return emissive(isEmissive);
    }

    default MaterialFinder disableDiffuse(int spriteIndex, boolean disable) {
        return disableDiffuse(disable);
    }

    default MaterialFinder disableAo(int spriteIndex, boolean disable) {
        return ambientOcclusion(disable ? TriState.FALSE : TriState.DEFAULT);
    }

    default MaterialFinder spriteDepth(int depth) {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "material.MaterialFinder#spriteDepth(int)", "修改材质的精灵图层深度（渲染器内部状态）");
    }
}
