package net.minecraftforge.client.model;

import java.util.List;
import net.minecraft.class_1921;
import net.minecraft.class_2350;
import net.minecraft.class_2680;
import net.minecraft.class_5819;
import net.minecraftforge.client.model.data.ModelData;

/**
 * 上游 Forge 47.4.28 的 {@code IDynamicBakedModel}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <ul>
 *   <li>{@link #getQuads(class_2680, class_2350, class_5819, ModelData, class_1921)} 上游是 {@code abstract}
 *       （带 {@link ModelData} 与 {@code RenderType} 的那一版，由模组的动态模型实现）。这里同样声明成抽象成员。</li>
 *   <li>{@link #method_4707}（原版三参 {@code getQuads}，intermediary 名就是它）上游是 {@code default}：
 *       实现是「有模型数据就按 {@code ModelData} 取，否则退回原版三参」。本仓没有 {@code ModelData}
 *       与 {@code RenderType} 的渲染管线，这条链断在第一跳，所以抛 {@link UnsupportedOperationException}；
 *       返回 {@code List.of()} 会让「模型没加载」与「模型没有面」变成同一件事。</li>
 * </ul>
 *
 * <p>泛型参数按上游写 {@code List<net.minecraft.class_777>}（{@code BakedQuad}）；描述符只看 erasure，
 * 所以这里用裸 {@code List} 与它逐字节等价，同时不需要在本仓核实 {@code class_777} 的泛型形参。
 */
public interface IDynamicBakedModel {

    /** 上游：带模型数据与渲染类型的取面入口。 */
    List getQuads(class_2680 state, class_2350 side, class_5819 random, ModelData modelData, class_1921 renderType);

    /**
     * 原版三参 {@code getQuads}（intermediary 名 {@code method_4707}）：上游在动态模型上的 default 覆盖。
     *
     * @throws UnsupportedOperationException 恒抛：本仓没有 ModelData 与 RenderType 的渲染管线（见类注释）
     */
    default List method_4707(class_2680 state, class_2350 side, class_5819 random) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.client.model.IDynamicBakedModel#getQuads(BlockState,Direction,RandomSource): 上游用 "
                        + "ModelData.INSTANCE 判定「有没有模型数据」再决定走哪条取面链，本仓没有 ModelData 与 "
                        + "RenderType 的渲染管线；返回空表会让「模型没加载」与「模型没有面」变成同一件事");
    }
}
