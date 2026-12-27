package net.minecraftforge.common.capabilities;

import net.minecraft.class_2350;
import net.minecraftforge.common.util.LazyOptional;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.capabilities.ICapabilityProvider}。
 *
 * <p>物品、方块实体、实体都靠它「被问一句：你有没有这个能力」。上游两个成员：
 * <ul>
 *   <li>抽象 {@code getCapability(Capability<T>, Direction)} —— 带方向的那一次，是真正的查询；</li>
 *   <li>默认 {@code getCapability(Capability<T>)} —— 就是把方向传 {@code null}。</li>
 * </ul>
 *
 * <p>方向形参用 intermediary 名 {@code class_2350}（{@code net.minecraft.core.Direction}）：模组的字节码里
 * 就是这个名字，声明成官方拼写反而对不上。
 */
public interface ICapabilityProvider {

    /**
     * 查这个提供者身上的能力；{@code facing} 为 {@code null} 表示「不分面」。
     *
     * <p>上游声明为抽象；本宿主给成 default 是为了让被注入 {@code ICapabilityProviderImpl} 的原版类
     * （{@code LevelChunk}，{@code class_2818}）有一个落点：它没有补丁面的 {@code capProvider} 字段，
     * 能力状态按实例挂在 {@link dev.unimute.host.patch.CapabilityMemberState#forLevelChunk(Object)} 上。
     * 成员面与上游同形（名字 + 描述符不变），只是修饰符由 abstract 变 default。
     */
    default <T> LazyOptional<T> getCapability(Capability<T> capability, class_2350 facing) {
        return dev.unimute.host.patch.CapabilityMemberState.forLevelChunk(this)
                .getCapability(capability, facing);
    }

    /** 不分面查询（上游默认实现：把 {@code null} 交给带方向的那一次）。 */
    default <T> LazyOptional<T> getCapability(Capability<T> capability) {
        return getCapability(capability, null);
    }
}
