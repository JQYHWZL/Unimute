package net.fabricmc.fabric.api.renderer.v1.mesh;

import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/mesh/QuadView
 *
 * <p>只读四边形视图（上游同名接口）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>23 个 abstract 方法：只有声明（上游同形）。</li>
 *   <li>{@link #spriteColor(int, int)} / {@link #spriteU(int, int)} / {@link #spriteV(int, int)}：
 *       <b>实现</b>，上游 default 就是转 {@code color(u)(v)}。</li>
 *   <li>{@link #copyTo(MutableQuadView)}：<b>实现</b>，上游 default 原文——先记住目标的 material，copyFrom，
 *       再把 material 还回去（**故意不复制材质**，上游注释写明了）。</li>
 *   <li>{@link #toVanilla(int, int[], int, boolean)}：<b>实现</b>，转 {@link #toVanilla(int[], int)}。</li>
 *   <li>{@link #toBakedQuad} 两个重载：<b>不实现</b>，抛缺口码——它们要构造原版 {@code class_777}
 *       （{@code BakedQuad}）与读 {@code class_1058}（sprite）的图集坐标，那是 Indigo 渲染管线的一部分，
 *       我们没有这条管线（见 {@code tools/classgate/shims/fabric/indigo/DECISION.md}）。</li>
 * </ul>
 *
 * <p>两个步长常量按上游定义算出来：{@code VANILLA_VERTEX_STRIDE = VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL
 * .getVertexSizeInteger()} = 8 个 int（pos 3 + color 1 + uv 2 + light 1 + normal 1），四边形 = 8 × 4 = 32。
 */
public interface QuadView {

    int VANILLA_VERTEX_STRIDE = 8;

    int VANILLA_QUAD_STRIDE = VANILLA_VERTEX_STRIDE * 4;

    float x(int vertexIndex);

    float y(int vertexIndex);

    float z(int vertexIndex);

    float posByIndex(int vertexIndex, int coordinateIndex);

    Vector3f copyPos(int vertexIndex, Vector3f target);

    boolean hasNormal(int vertexIndex);

    float normalX(int vertexIndex);

    float normalY(int vertexIndex);

    float normalZ(int vertexIndex);

    Vector3f copyNormal(int vertexIndex, Vector3f target);

    Vector3f faceNormal();

    float u(int vertexIndex);

    float v(int vertexIndex);

    Vector2f copyUv(int vertexIndex, Vector2f target);

    int lightmap(int vertexIndex);

    net.minecraft.class_2350 lightFace();

    RenderMaterial material();

    net.minecraft.class_2350 cullFace();

    net.minecraft.class_2350 nominalFace();

    int color(int vertexIndex);

    int colorIndex();

    int tag();

    void toVanilla(int[] target, int targetIndex);

    default int spriteColor(int vertexIndex, int spriteIndex) {
        return color(vertexIndex);
    }

    default float spriteU(int vertexIndex, int spriteIndex) {
        return u(vertexIndex);
    }

    default float spriteV(int vertexIndex, int spriteIndex) {
        return v(vertexIndex);
    }

    default void copyTo(MutableQuadView target) {
        RenderMaterial material = target.material();
        target.copyFrom(this);
        target.material(material);
    }

    default void toVanilla(int spriteIndex, int[] target, int targetIndex, boolean isItem) {
        toVanilla(target, targetIndex);
    }

    default net.minecraft.class_777 toBakedQuad(net.minecraft.class_1058 sprite) {
        throw dev.unimute.host.shims.IndigoCapabilities.unimplemented("QuadView#toBakedQuad(class_1058)",
                "构造原版 BakedQuad（class_777）并写入四边形顶点数据");
    }

    default net.minecraft.class_777 toBakedQuad(int spriteIndex, net.minecraft.class_1058 sprite, boolean isItem) {
        throw dev.unimute.host.shims.IndigoCapabilities.unimplemented("QuadView#toBakedQuad(int, class_1058, boolean)",
                "构造原版 BakedQuad（class_777）并写入四边形顶点数据");
    }
}
