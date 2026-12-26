package net.neoforged.neoforge.client;

/**
 * NeoForge 1.21.1 的 {@code RenderTypeGroup}（与上游同样的三渲染类型记录）。
 */
public record RenderTypeGroup(net.minecraft.class_1921 block, net.minecraft.class_1921 entity,
        net.minecraft.class_1921 entityFabulous) {

    public RenderTypeGroup {
        if ((block == null) != (entity == null) || (block == null) != (entityFabulous == null)) {
            throw new IllegalArgumentException(
                    "The render types in a group must either be all null, or all non-null.");
        }
    }

    public RenderTypeGroup(net.minecraft.class_1921 block, net.minecraft.class_1921 entity) {
        this(block, entity, entity);
    }

    public boolean isEmpty() {
        return block == null;
    }
}
