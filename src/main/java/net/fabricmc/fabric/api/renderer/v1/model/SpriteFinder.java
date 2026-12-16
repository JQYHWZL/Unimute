package net.fabricmc.fabric.api.renderer.v1.model;

import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/model/SpriteFinder
 *
 * <p>图集精灵查找（上游同名接口）。
 *
 * <p>逐成员：{@code find(QuadView)} 与 {@code find(float, float)} 只有声明；
 * {@code find(QuadView, int)} 这个废弃重载**实现**（上游原文转 {@code find(quad)}）；
 * {@code get(class_1059)} **不实现**——它要从原版图集（{@code class_1059}）里读回精灵索引，
 * 那是渲染管线侧的图集索引器（上游是 {@code SpriteFinderImpl}），我们没有。
 */
public interface SpriteFinder {

    static SpriteFinder get(net.minecraft.class_1059 atlas) {
        throw net.fabricmc.fabric.api.renderer.v1.mesh.IndigoCapability.unimplemented(
                "model.SpriteFinder#get(class_1059)", "在原版图集上建精灵索引（渲染管线侧的 SpriteFinderImpl）");
    }

    net.minecraft.class_1058 find(QuadView quad);

    net.minecraft.class_1058 find(float u, float v);

    @Deprecated
    default net.minecraft.class_1058 find(QuadView quad, int textureIndex) {
        return find(quad);
    }
}
