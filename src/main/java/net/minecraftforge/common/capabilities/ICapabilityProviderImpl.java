package net.minecraftforge.common.capabilities;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.capabilities.ICapabilityProviderImpl}。
 *
 * <p>上游公开面经 Forge 1.20.1-47.4.28 universal jar {@code javap -v} 核实为 {@code public interface}
 * （{@code flags: (0x0601) ACC_PUBLIC, ACC_INTERFACE, ACC_ABSTRACT}），并标注 JetBrains {@code @ApiStatus.Internal}
 * 提示模组不要主动实现：它把「这是容器自己」与「这是别人给的提供者」分开——容器之间能比较兼容性，也能成批失效/复活。
 *
 * <p><b>为什么必须 {@code public}</b>：本接口在 {@code forge-interface-injection.tsv} 中被注入到
 * {@code net/minecraft/world/level/chunk/LevelChunk}（intermediary {@code net/minecraft/class_2818}）上。
 * JVMS 规定非 {@code public} 接口的实现类必须与接口属于同一 runtime package（同包名且同一 ClassLoader），
 * 包名 {@code net.minecraft} 与 {@code net.minecraftforge.common.capabilities} 不同，一旦接口缺 {@code public}，
 * 类定义阶段必抛 {@code IllegalAccessError: class net.minecraft.class_2818 cannot access its superinterface ...}，
 * 游戏加载区块即崩溃。因此用 {@code public} 满足 JVM 跨包可见性，不鼓励模组实现这一点与上游一致由约定约束。
 *
 * <p>它的实现方 {@link CapabilityProvider} 有一处与上游不同、必须知道：**收集是首次使用时做的，
 * 不在构造器里**（构造期做会把每次 {@code new ItemStack} 变成一次总线派发，且监听者再 new 就递归）。
 * 所以「刚构造完、还没查过」的容器是空集合，第一次 {@code getCapability} 才把能力装进来。
 *
 * <p>与上游的差异还有一处：上游还有 {@code areCapsCompatible(CapabilityDispatcher)} 这个重载，
 * 而 {@code CapabilityDispatcher} 是另一条线（能力登记与派发）的类型，这里还没有；所以只保留
 * {@code areCapsCompatible(CapabilityProvider)}。等那条线落地时两处要合并成一份判据，不许并存两份。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public interface ICapabilityProviderImpl<B extends ICapabilityProviderImpl<B>> extends ICapabilityProvider {

    /**
     * 不只 {@link CapabilityProvider} 的子类会被注入本接口：{@code LevelChunk}（{@code class_2818}）
     * 也是直接实现方，而它并不继承 {@code CapabilityProvider}。上游给区块补了 {@code capProvider} 字段；
     * 本宿主没有那个字段，所以下面三个上游成员（{@code areCapsCompatible}/{@code invalidateCaps}/
     * {@code reviveCaps}）给出 default：区块的能力状态按实例挂在
     * {@link dev.unimute.host.patch.CapabilityMemberState#forLevelChunk(Object)} 上
     * （{@code CapabilityProvider} 自己的实现仍优先——它实现了这些方法）。
     *
     * <p>{@code getCapability} 不在这里再声明一次：上游 {@code ICapabilityProviderImpl} 没有它
     * （继承自 {@link ICapabilityProvider}），本宿主把那条 default 放在父接口上，成员面与上游同形。
     */

    /**
     * 两份容器承载的能力集合是否能互相替代（上游用于区块/实体的能力比对）。
     * 比较口径是本接口挂着的提供者与对方挂着的提供者逐个实例同一（空集对空集为真）。
     */
    default boolean areCapsCompatible(CapabilityProvider<B> other) {
        java.util.Map<net.minecraft.class_2960, ICapabilityProvider> theirs =
                other.attached == null ? java.util.Map.of() : other.attached;
        return dev.unimute.host.patch.CapabilityMemberState.levelChunkCompatible(
                this, theirs.values());
    }

    /** 让所有承载的能力失效：之后 {@code getCapability} 一律给空，直到 {@code reviveCaps()}。 */
    default void invalidateCaps() {
        dev.unimute.host.patch.CapabilityMemberState.invalidateLevelChunkCaps(this);
    }

    /** 重新让能力可用（复制一份已失效容器的能力时用）。 */
    default void reviveCaps() {
        dev.unimute.host.patch.CapabilityMemberState.reviveLevelChunkCaps(this);
    }

    /**
     * 上游的 {@code CapabilityDispatcher} 重载：本宿主的区块能力挂在实例状态（提供者列表）上，
     * 没有打包成 {@code CapabilityDispatcher}（与 {@code CapabilityProvider} 同一口径，带码拒绝）。
     */
    default boolean areCapsCompatible(net.minecraftforge.common.capabilities.CapabilityDispatcher a0) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " unimute 垫片未实现 ICapabilityProviderImpl#areCapsCompatible(CapabilityDispatcher)："
                        + "本宿主的区块能力挂在实例状态（提供者列表）上，没有打包成 CapabilityDispatcher；"
                        + "返回 true 会让模组把两份不等价的能力容器当成等价");
    }
}
