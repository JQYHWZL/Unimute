package net.minecraftforge.common.extensions;

import net.minecraft.class_1297;
import net.minecraft.class_2338;
import net.minecraft.class_243;

/**
 * 上游 Forge 47.4.28 的 {@code IForgePlayer}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <p>上游七个成员逐个照抄（{@code libs/shim-surface/shim-surface-gaps.tsv} 里那七行已消），连同本类原有的
 * {@link #isCloseEnough}。八条全部抛 {@link UnsupportedOperationException}，理由只有一族：
 *
 * <ul>
 *   <li>{@code getBlockReach()} / {@code getEntityReach()} 上游读 {@code ForgeMod.BLOCK_REACH} /
 *       {@code ENTITY_REACH} 两个自定义属性；本仓没有自定义属性系统（{@code ForgeMod} 只答版本与身份），
 *       返回一个常数（5.0 / 3.0）就是编数据——模组会按它判定「玩家够不够得着」。</li>
 *   <li>{@code canReach*} 一族上游全部建在上面两个数上（{@code getEyePosition().distanceToSqr(...) <= reach²}），
 *       所以它们一起缺席；其中 {@code canReach(class_2338, double)} 还有一次「取方块中心」的重心换算，
 *       那条换算必须有真实 reach 才有意义。</li>
 * </ul>
 *
 * <p>已实现的一条是 {@link #isCloseEnough} 的<b>签名</b>（上游也是 default），行为同样抛——见它的消息。
 */
public interface IForgePlayer {

    /**
     * 上游语义：本玩家到 {@code entity} 的「眼到最近角」距离是否小于 {@code dist}。
     *
     * @throws UnsupportedOperationException 恒抛：判据需要的三个 MC 方法句柄在本视图未核实（见类注释）
     */
    default boolean isCloseEnough(class_1297 entity, double dist) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#isCloseEnough: 判据需要 getEyePosition()/"
                        + "getBoundingBox().inflate(getPickRadius())/distanceToSqr(Vec3) 三个 MC 方法，"
                        + "它们在本仓的 intermediary 视图里没有核实到稳定句柄；接口本身已提供以保证 link 期不炸");
    }

    /** 上游：方块交互距离（{@code ForgeMod.BLOCK_REACH} 属性的值）。 */
    default double getBlockReach() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#getBlockReach: 上游读自定义属性 ForgeMod.BLOCK_REACH，"
                        + "本仓没有自定义属性系统；返回常数会让「够不着」的判定失真");
    }

    /** 上游：实体交互距离（{@code ForgeMod.ENTITY_REACH} 属性的值）。 */
    default double getEntityReach() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#getEntityReach: 同 getBlockReach，缺 ForgeMod.ENTITY_REACH 属性");
    }

    /** 上游：未按方块放大的原始距离判定（实体版）。 */
    default boolean canReachRaw(class_1297 entity, double dist) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#canReachRaw(Entity,double): 上游用眼位到实体包围盒最近点的距离，"
                        + "缺 getEyePosition 与包围盒最近点两个句柄");
    }

    /** 上游：未按方块放大的原始距离判定（方块坐标版）。 */
    default boolean canReachRaw(class_2338 pos, double dist) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#canReachRaw(BlockPos,double): 上游取方块中心再算距离，"
                        + "缺 getEyePosition 句柄");
    }

    /** 上游：能否够到某个实体的交互范围（按 block reach 放大）。 */
    default boolean canReach(class_1297 entity, double dist) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#canReach(Entity,double): 建在 getEntityReach() 上，"
                        + "而它缺自定义属性");
    }

    /** 上游：能否够到某个方块位置。 */
    default boolean canReach(class_2338 pos, double dist) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#canReach(BlockPos,double): 建在 getBlockReach() 上，"
                        + "而它缺自定义属性");
    }

    /** 上游：能否够到某个点。 */
    default boolean canReach(class_243 pos, double dist) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgePlayer#canReach(Vec3,double): 建在 getBlockReach() 上，"
                        + "而它缺自定义属性");
    }
}
