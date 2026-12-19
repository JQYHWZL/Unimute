package net.fabricmc.fabric.api.renderer.v1;

import net.fabricmc.fabric.api.renderer.v1.material.MaterialFinder;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.minecraft.class_2960;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code net.fabricmc.fabric.api.renderer.v1.Renderer}。
 *
 * <p>upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/Renderer
 *
 * <p>上游的渲染器接口：Fabric API 把「四边形怎么编码、材质怎么登记」交给渲染器实现（Indigo 是官方那个）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #materialFinder()} / {@link #meshBuilder()} / {@link #materialById(net.minecraft.class_2960)} /
 *       {@link #registerMaterial(net.minecraft.class_2960, RenderMaterial)}：<b>只有声明</b>——上游也全是 abstract。
 *       真正的实现是 Indigo 的渲染管线，我们没有（见 {@code tools/classgate/shims/fabric/indigo/DECISION.md}
 *       与 {@code records} 里的能力缺口登记）。</li>
 * </ul>
 *
 * <p><b>为什么只声明不抛</b>：这是接口。接口上的 abstract 方法没有「返回假值」的余地——谁来 {@code implements}
 * 它，谁就得给实现；我们自己的宿主不实现渲染器，模组拿到的实例只会来自一个真实实现。
 */
public interface Renderer {

    RenderMaterial materialById(net.minecraft.class_2960 id);

    MaterialFinder materialFinder();

    MeshBuilder meshBuilder();

    boolean registerMaterial(net.minecraft.class_2960 id, RenderMaterial material);
}
