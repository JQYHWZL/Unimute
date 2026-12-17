package net.minecraftforge.client;

import net.minecraft.class_1921;

/**
 * 一组功能等价的渲染类型（对标 Forge 1.20.1 / 47.4.28 的 {@code net.minecraftforge.client.RenderTypeGroup}）。
 *
 * <p>上游原文（{@code forge-1.20.1-47.4.28-sources.jar}）：
 * <pre>
 * public record RenderTypeGroup(RenderType block, RenderType entity, RenderType entityFabulous) {
 *     public static RenderTypeGroup EMPTY = new RenderTypeGroup(null, null, null);
 *     RenderTypeGroup {  // 紧凑构造器
 *         if ((block == null) != (entity == null) || (block == null) != (entityFabulous == null))
 *             throw new IllegalArgumentException("The render types in a group must either be all null, or all non-null.");
 *     }
 *     public RenderTypeGroup(RenderType block, RenderType entity) { this(block, entity, entity); }
 *     public boolean isEmpty() { return block == null; }
 * }
 * </pre>
 * 三个都保留：紧凑构造器里的那条不变式是语义的一部分（「要么全有、要么全无」），
 * {@code EMPTY} 是真实例（模组会 `==` 比它、也会直接读它）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public record RenderTypeGroup(class_1921 block, class_1921 entity, class_1921 entityFabulous) {

    public static RenderTypeGroup EMPTY = new RenderTypeGroup(null, null, null);

    public RenderTypeGroup {
        if ((block == null) != (entity == null) || (block == null) != (entityFabulous == null)) {
            throw new IllegalArgumentException(
                    "The render types in a group must either be all null, or all non-null.");
        }
    }

    public RenderTypeGroup(class_1921 block, class_1921 entity) {
        this(block, entity, entity);
    }

    public boolean isEmpty() {
        return block == null;
    }
}
