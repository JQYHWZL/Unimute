package net.fabricmc.fabric.api.renderer.v1.mesh;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/mesh/MeshBuilder
 *
 * <p>上游同名接口：往 mesh 里追加四边形的入口。两个成员都只有声明（上游也全是 abstract）。
 */
public interface MeshBuilder {

    QuadEmitter getEmitter();

    Mesh build();
}
