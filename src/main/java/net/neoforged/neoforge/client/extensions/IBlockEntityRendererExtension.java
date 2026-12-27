package net.neoforged.neoforge.client.extensions;

/**
 * NeoForge 1.21.1：{@code net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/client/extensions/IBlockEntityRendererExtension.java}。
 * 默认实现与上游一致：渲染包围盒取方块实体所在方块的单位立方（`new AABB(blockEntity.getBlockPos())`）。
 */
public interface IBlockEntityRendererExtension<T extends net.minecraft.class_2586> {
    default net.minecraft.class_238 getRenderBoundingBox(T blockEntity) {
        return new net.minecraft.class_238(blockEntity.method_11016());
    }
}
