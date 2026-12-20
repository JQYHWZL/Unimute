package net.minecraftforge.common.extensions;

import net.minecraft.class_1297;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.extensions.IForgePlayer}：
 * 接口注入到 {@code class_1657}（Player）上的扩展面。
 *
 * <h2>为什么必须存在</h2>
 *
 * <p>本仓的接口注入表把 {@code class_1657 → IForgePlayer} 这条登记在册。类缺席时，模组字节在 link 期
 * 直接 {@code NoClassDefFoundError}——**这条是另一位在 CI 上撞到的**，所以优先补。
 *
 * <h2>基准与参考</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/extensions/IForgePlayer.java}。它只有一个成员：
 * {@code default boolean isCloseEnough(Entity, double)}——「眼到最近角」的距离判据
 * （按 pick radius 膨胀包围盒，比原版宽松）。
 *
 * <p><b>实现了</b>：接口本身。
 *
 * <p><b>没实现</b>：{@link #isCloseEnough} 的**判据本体**——上游用
 * {@code getEyePosition()} + {@code getBoundingBox().inflate(getPickRadius())} + {@code distanceToSqr(Vec3)}，
 * 这三个方法在我们这份 intermediary 视图里没有核实到稳定句柄（{@code class_238} 上只查到
 * {@code method_1014(double)} 这类膨胀方法，没有以 {@code class_243} 为参的距离方法）。
 * 按「不许编」的口径，这里抛 {@link UnsupportedOperationException} 并说明——**接口存在**保证 link 期不炸，
 * 调用这条判据时得到的是明确的「未实现」，而不是一个算错的布尔。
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
}
