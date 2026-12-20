package net.minecraftforge.client;

import net.minecraft.class_1087;
import net.minecraft.class_1799;
import net.minecraft.class_1921;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.client.RenderTypeHelper}：
 * 「把区块用的渲染类型换成实体/物品用的那一档」。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code getEntityRenderType(RenderType, boolean)} 被真实调用（1 处）；其余两个方法是类型面。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M getEntityRenderType(class_1921, Z)class_1921
 * M getFallbackItemRenderType(class_1799, class_1087, Z)class_1921
 * M getMovingBlockRenderType(class_1921)class_1921
 * </pre>
 *
 * <p><b>实现了</b>：三个方法都返回**传入的那一档**（透传），并在 javadoc 里写明原因：
 * Forge 的实现需要 {@code TextureAtlas.LOCATION_BLOCKS} 与实体图集的位置常量去重建一份
 * {@code entitySolid}/{@code entityCutout} 变体，而本宿主不替换纹理图集（我们的客户端钩子不接管图集）。
 * **透传是「按区块的类型画」**，不是编一个假类型：模组拿到的仍然是一个能渲染的类型对象。
 *
 * <p><b>没实现</b>：Forge 的图集替换映射本身（它需要图集位置常量与 {@code RenderType} 的工厂方法组合）。
 * 如果将来客户端图集由我们接管，这三个方法就该改成真映射——那时透传会在视觉上表现为「实体用了区块光照」。
 */
public final class RenderTypeHelper {

    private RenderTypeHelper() {
    }

    /** 上游语义：实体渲染时把区块类型换成实体那一档；我们不替换图集，因此透传。 */
    public static class_1921 getEntityRenderType(class_1921 chunkRenderType, boolean blockEntity) {
        if (chunkRenderType == null) {
            throw new IllegalArgumentException("区块渲染类型不得为空：没有它就无法决定实体用哪一档");
        }
        return chunkRenderType;
    }

    /** 上游语义：物品渲染的兜底类型；同样透传（理由见类注释）。 */
    public static class_1921 getFallbackItemRenderType(class_1799 stack, class_1087 model, boolean blockEntity) {
        if (model == null) {
            throw new IllegalArgumentException("baked model 不得为空：没有模型就没有兜底的渲染类型可谈");
        }
        return net.minecraft.class_1921.method_23583();
    }

    /** 上游语义：移动中的方块（活塞/运输船）用哪一档；透传。 */
    public static class_1921 getMovingBlockRenderType(class_1921 renderType) {
        if (renderType == null) {
            throw new IllegalArgumentException("渲染类型不得为空：没有它就无法给出移动方块的档位");
        }
        return renderType;
    }
}
