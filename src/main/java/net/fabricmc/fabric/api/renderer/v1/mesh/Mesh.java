package net.fabricmc.fabric.api.renderer.v1.mesh;

import java.util.function.Consumer;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/mesh/Mesh
 *
 * <p>一束四边形（上游同名接口）。
 *
 * <p>逐成员：
 * <ul>
 *   <li>{@link #forEach(Consumer)}：只有声明（上游 abstract）。</li>
 *   <li>{@link #outputTo(QuadEmitter)}：**实现**，上游 default 原文——逐条 {@code copyFrom} 再 {@code emit}。</li>
 * </ul>
 */
public interface Mesh {

    void forEach(Consumer<QuadView> consumer);

    default void outputTo(QuadEmitter emitter) {
        forEach(quad -> {
            emitter.copyFrom(quad);
            emitter.emit();
        });
    }
}
