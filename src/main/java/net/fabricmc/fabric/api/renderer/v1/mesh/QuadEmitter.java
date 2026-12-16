package net.fabricmc.fabric.api.renderer.v1.mesh;

import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/mesh/QuadEmitter
 *
 * <p>把四边形交给渲染器（上游同名接口）。上游这一族 default 全是「转发到 {@code MutableQuadView} 的同名方法再
 * {@code return this}」——**这些转发是纯机械的，所以全部照抄实现**，不需要渲染管线。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>15 个 abstract（{@code emit}、{@code material}、{@code copyFrom}、{@code pos/uv/normal/spriteBake/tag/…}
 *       的标量版）：只有声明，由渲染器实现。</li>
 *   <li>所有 {@code default} 转发版：**实现**（照上游原文：{@code MutableQuadView.super.xxx(...); return this;}）。</li>
 *   <li>{@code spriteUnitSquare}/{@code uvUnitSquare}：**实现**，上游原文是四次 {@code uv(...)} / 转 {@code uvUnitSquare()}。</li>
 *   <li>{@link #square(net.minecraft.class_2350, float, float, float, float, float)}：**不实现**，抛缺口码——
 *       它的方法体按 {@code class_2350}（Direction）的六个枚举常量分支，而我们没有成员级映射把
 *       {@code Direction.UP} 这类常量钉到 intermediary 的 {@code field_*} 上；照猜写就会把「上」写成别的方向。</li>
 * </ul>
 */
public interface QuadEmitter extends MutableQuadView {

    float CULL_FACE_EPSILON = 0.00001f;

    QuadEmitter emit();

    @Override
    default QuadEmitter pos(int vertexIndex, Vector3f pos) {
        MutableQuadView.super.pos(vertexIndex, pos);
        return this;
    }

    @Override
    default QuadEmitter color(int c0, int c1, int c2, int c3) {
        MutableQuadView.super.color(c0, c1, c2, c3);
        return this;
    }

    @Override
    default QuadEmitter uv(int vertexIndex, Vector2f uv) {
        MutableQuadView.super.uv(vertexIndex, uv);
        return this;
    }

    @Override
    default QuadEmitter lightmap(int b0, int b1, int b2, int b3) {
        MutableQuadView.super.lightmap(b0, b1, b2, b3);
        return this;
    }

    @Override
    default QuadEmitter normal(int vertexIndex, Vector3f normal) {
        MutableQuadView.super.normal(vertexIndex, normal);
        return this;
    }

    @Override
    default QuadEmitter spriteColor(int vertexIndex, int spriteIndex, int color) {
        MutableQuadView.super.spriteColor(vertexIndex, spriteIndex, color);
        return this;
    }

    @Override
    default QuadEmitter spriteColor(int spriteIndex, int c0, int c1, int c2, int c3) {
        MutableQuadView.super.spriteColor(spriteIndex, c0, c1, c2, c3);
        return this;
    }

    @Override
    default QuadEmitter sprite(int vertexIndex, int spriteIndex, float u, float v) {
        MutableQuadView.super.sprite(vertexIndex, spriteIndex, u, v);
        return this;
    }

    @Override
    default QuadEmitter spriteBake(int spriteIndex, net.minecraft.class_1058 sprite, int bakeFlags) {
        MutableQuadView.super.spriteBake(spriteIndex, sprite, bakeFlags);
        return this;
    }

    @Override
    default QuadEmitter fromVanilla(int[] quadData, int startIndex, boolean isItem) {
        MutableQuadView.super.fromVanilla(quadData, startIndex, isItem);
        return this;
    }

    default QuadEmitter uvUnitSquare() {
        uv(0, 0, 0);
        uv(1, 0, 1);
        uv(2, 1, 1);
        uv(3, 1, 0);
        return this;
    }

    default QuadEmitter spriteUnitSquare(int spriteIndex) {
        uvUnitSquare();
        return this;
    }

    default QuadEmitter square(net.minecraft.class_2350 nominalFace,
                               float left, float bottom, float right, float top, float depth) {
        throw IndigoCapabilities.unimplemented("mesh.QuadEmitter#square(class_2350, float, float, float, float, float)",
                "按 Direction 的六个枚举常量分支拼四边形（需要 Direction 常量到 field_* 的成员级映射）");
    }
}
