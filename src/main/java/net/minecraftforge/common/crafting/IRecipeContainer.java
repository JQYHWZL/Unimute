package net.minecraftforge.common.crafting;

import net.minecraft.class_1731;
import net.minecraft.class_8566;

/**
 * 能拿出合成结果与合成格的容器（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.common.crafting.IRecipeContainer}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…IRecipeContainer'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：两个抽象成员，<b>全部声明</b>。
 * {@code getCraftResult} 是 {@code ResultSlot}（{@code class_1731}），
 * {@code getCraftMatrix} 是 {@code CraftingContainer}（{@code class_8566}）——
 * 后者的 intermediary 名在 1.20.1 是 {@code class_8566}，不是旧版的 {@code class_1730}。
 */
public interface IRecipeContainer {

    class_1731 getCraftResult();

    class_8566 getCraftMatrix();
}
