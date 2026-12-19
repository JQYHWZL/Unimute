package net.fabricmc.fabric.api.renderer.v1.mesh;

import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/mesh/MutableQuadView
 *
 * <p>可写四边形视图（上游同名接口）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@code BAKE_*} 八个常量：**照上游取值**（{@code ROTATE_NONE=0}、{@code 90=1}、{@code 180=2}、
 *       {@code 270=3}、{@code LOCK_UV=4}、{@code FLIP_U=8}、{@code FLIP_V=16}、{@code NORMALIZED=32}），
 *       这些是位掩码，值错一位就等于给模组换了语义。</li>
 *   <li>14 个 abstract 方法：只有声明。</li>
 *   <li>纯转发的 default（{@code pos/normal/uv(Vector)}、{@code color(c0..c3)}、{@code lightmap(b0..b3)}、
 *       {@code sprite(…, u, v)}、{@code spriteColor(…)}、{@code fromVanilla(int[],int,boolean)}）：
 *       **实现**，上游 default 原文都是调同族抽象方法。</li>
 *   <li>{@link #spriteBake(net.minecraft.class_1058, int)}：只有声明（上游 abstract，由渲染器实现）。</li>
 *   <li>{@link #spriteBake(int, net.minecraft.class_1058, int)}（废弃重载）：**实现**，转在 {@code (sprite, flags)}
 *       上——它不需要渲染管线，只是旧签名。</li>
 * </ul>
 */
public interface MutableQuadView extends QuadView {

    int BAKE_ROTATE_NONE = 0;

    int BAKE_ROTATE_90 = 1;

    int BAKE_ROTATE_180 = 2;

    int BAKE_ROTATE_270 = 3;

    int BAKE_LOCK_UV = 4;

    int BAKE_FLIP_U = 8;

    int BAKE_FLIP_V = 16;

    int BAKE_NORMALIZED = 32;

    MutableQuadView pos(int vertexIndex, float x, float y, float z);

    default MutableQuadView pos(int vertexIndex, Vector3f pos) {
        return pos(vertexIndex, pos.x, pos.y, pos.z);
    }

    MutableQuadView color(int vertexIndex, int color);

    default MutableQuadView color(int c0, int c1, int c2, int c3) {
        color(0, c0);
        color(1, c1);
        color(2, c2);
        color(3, c3);
        return this;
    }

    MutableQuadView uv(int vertexIndex, float u, float v);

    default MutableQuadView uv(int vertexIndex, Vector2f uv) {
        return uv(vertexIndex, uv.x, uv.y);
    }

    MutableQuadView spriteBake(net.minecraft.class_1058 sprite, int bakeFlags);

    default MutableQuadView spriteBake(int spriteIndex, net.minecraft.class_1058 sprite, int bakeFlags) {
        return spriteBake(sprite, bakeFlags);
    }

    MutableQuadView lightmap(int vertexIndex, int lightmap);

    default MutableQuadView lightmap(int b0, int b1, int b2, int b3) {
        lightmap(0, b0);
        lightmap(1, b1);
        lightmap(2, b2);
        lightmap(3, b3);
        return this;
    }

    MutableQuadView normal(int vertexIndex, float x, float y, float z);

    default MutableQuadView normal(int vertexIndex, Vector3f normal) {
        return normal(vertexIndex, normal.x, normal.y, normal.z);
    }

    MutableQuadView cullFace(net.minecraft.class_2350 cullFace);

    MutableQuadView nominalFace(net.minecraft.class_2350 nominalFace);

    MutableQuadView material(RenderMaterial material);

    MutableQuadView colorIndex(int colorIndex);

    MutableQuadView tag(int tag);

    MutableQuadView copyFrom(QuadView quad);

    MutableQuadView fromVanilla(int[] quadData, int startIndex);

    MutableQuadView fromVanilla(net.minecraft.class_777 quad, RenderMaterial material, net.minecraft.class_2350 cullFace);

    default MutableQuadView fromVanilla(int[] quadData, int startIndex, boolean isItem) {
        return fromVanilla(quadData, startIndex);
    }

    default MutableQuadView spriteColor(int vertexIndex, int spriteIndex, int color) {
        return color(vertexIndex, color);
    }

    default MutableQuadView spriteColor(int spriteIndex, int c0, int c1, int c2, int c3) {
        color(c0, c1, c2, c3);
        return this;
    }

    default MutableQuadView sprite(int vertexIndex, int spriteIndex, float u, float v) {
        return uv(vertexIndex, u, v);
    }

    default MutableQuadView sprite(int vertexIndex, int spriteIndex, net.minecraft.class_241 uv) {
        throw dev.unimute.host.shims.IndigoCapabilities.unimplemented(
                "mesh.MutableQuadView#sprite(int, int, class_241)",
                "读原版 Vec2f（class_241）的坐标分量——它的字段在 intermediary 里是 field_*，我们没做成员级映射");
    }
}
