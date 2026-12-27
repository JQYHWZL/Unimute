package net.minecraftforge.client.model;

import java.util.List;
import net.minecraft.class_1921;
import net.minecraft.class_2350;
import net.minecraft.class_2680;
import net.minecraft.class_5819;
import net.minecraft.class_777;
import net.minecraft.class_1087;
import net.minecraftforge.client.model.data.ModelData;

/**
 * 上游 Forge 47.4.28 的 {@code IDynamicBakedModel}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。上游还
 * {@code extends BakedModel}（{@code class_1087}），这里一并接上——模组把动态模型放进原版模型管线时，
 * 父接口不能少。
 *
 * <h2>成员级面：按上游字节逐条对齐</h2>
 *
 * <p>形态取自 {@code javap -cp forge-1.20.1-47.4.28-universal.jar net.minecraftforge.client.model.IDynamicBakedModel}：
 *
 * <ul>
 *   <li>{@link #getQuads}（五参，带 {@link ModelData} 与 {@code RenderType}）上游是 {@code abstract}，
 *       由模组的动态模型实现。这里同样声明成抽象成员。</li>
 *   <li>{@link #method_4707}（原版三参 {@code getQuads}，上游以 SRG 名 {@code m_213637_} 出现，在我们视图里是
 *       {@code method_4707}）上游是 {@code default}：按 {@code ModelData} 决定走哪条取面链。本仓没有
 *       {@code ModelData} 与 {@code RenderType} 的渲染管线，这条链断在第一跳，所以抛
 *       {@link UnsupportedOperationException}；返回 {@code List.of()} 会让「模型没加载」与「模型没有面」
 *       变成同一件事。</li>
 * </ul>
 *
 * <p>返回类型按上游写 {@code List<class_777>}（{@code BakedQuad}）；两条方法的描述符都是
 * {@code ()Ljava/util/List;}，泛型只在源码层面区分。
 */
public interface IDynamicBakedModel extends class_1087 {

    /** 上游：带模型数据与渲染类型的取面入口（抽象成员，由模组的动态模型给出）。 */
    List<class_777> getQuads(
            class_2680 state, class_2350 side, class_5819 random, ModelData modelData, class_1921 renderType);

    /**
     * 原版三参 {@code getQuads}（intermediary 名 {@code method_4707}）：上游在动态模型上的 default 覆盖。
     *
     * @throws UnsupportedOperationException 恒抛：本仓没有 ModelData 与 RenderType 的渲染管线（见类注释）
     */
    default List<class_777> method_4707(class_2680 state, class_2350 side, class_5819 random) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.client.model.IDynamicBakedModel#getQuads(BlockState,Direction,RandomSource): 上游用 "
                        + "ModelData.INSTANCE 判定「有没有模型数据」再决定走哪条取面链，本仓没有 ModelData 与 "
                        + "RenderType 的渲染管线；返回空表会让「模型没加载」与「模型没有面」变成同一件事");
    }
    // region forge1211gen2 net/minecraftforge/client/model/IDynamicBakedModel
    default java.util.List getQuads(net.minecraft.class_2680 a0, net.minecraft.class_2350 a1, net.minecraft.class_5819 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.IDynamicBakedModel#getQuads(Lnet/minecraft/class_2680;Lnet/minecraft/class_2350;Lnet/minecraft/class_5819;)Ljava/util/List;");
    }
    // endregion forge1211gen2
}
