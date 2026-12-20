package net.minecraftforge.client.model;

import java.util.List;
import net.minecraft.class_2350;
import net.minecraft.class_2680;
import net.minecraft.class_5819;
import net.minecraft.class_777;

/**
 * 上游 Forge 47.4.28 的 {@code IDynamicBakedModel}：接口注入到 {@code class_1087}（BakedModel）上，
 * 让模型能按「方块状态 + 面 + 随机源」动态取面。
 *
 * <h2>成员级对齐（本轮）</h2>
 *
 * <p>上游只有一个 default：{@code getQuads(BlockState, Direction, RandomSource)}。
 *
 * <p><b>声明了成员、未实现行为</b>：上游的 default 会按状态查动态模型（需要模型内部的面表），而我们这边
 * {@code class_1087} 只有 {@code method_4707}（原版 getQuads），没有「动态模型」那一层。
 * 这里抛 {@link UnsupportedOperationException} 并带码——**实现方（真动态模型）会覆盖它**，
 * 而「没覆盖却调到这里」必须是一次明确失败，不是一个空列表（空列表 = 这个模型什么都不画）。
 */
public interface IDynamicBakedModel {

    /**
     * @throws UnsupportedOperationException 恒抛：动态模型的状态查表面未实现（见类注释）
     */
    default List<class_777> method_4707(class_2680 state, class_2350 side, class_5819 random) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IDynamicBakedModel#getQuads：本仓没有动态模型的状态查表面；实现方应覆盖本方法");
    }
}
