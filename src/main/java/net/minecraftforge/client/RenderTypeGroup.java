package net.minecraftforge.client;

import net.minecraft.class_1921;

/**
 * 一组功能等价的渲染类型（对标 Forge 1.20.1-47.4.28 的 {@code net.minecraftforge.client.RenderTypeGroup}）：
 * {@code block} 与 {@code entity}/{@code entityFabulous} 要么全为 null、要么全非空。
 *
 * <p>上游原文：`public record RenderTypeGroup(RenderType block, RenderType entity, RenderType entityFabulous)`，
 * 紧凑构造器校验三者一致；两参构造器令 {@code entityFabulous = entity}；{@link #isEmpty()} 判 {@code block == null}。
 */
public record RenderTypeGroup(class_1921 block, class_1921 entity, class_1921 entityFabulous) {

    public static RenderTypeGroup EMPTY = new RenderTypeGroup(null, null, null);

    public RenderTypeGroup {
        if ((block == null) != (entity == null) || (block == null) != (entityFabulous == null)) {
            throw new IllegalArgumentException("The render types in a group must either be all null, or all non-null.");
        }
    }

    public RenderTypeGroup(class_1921 block, class_1921 entity) {
        this(block, entity, entity);
    }

    public boolean isEmpty() {
        return block == null;
    }
}
