package net.minecraftforge.registries;

import net.minecraft.class_2960;

/**
 * 可修改的注册表（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.registries.IForgeRegistryModifiable}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…IForgeRegistryModifiable'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：三个抽象成员，<b>全部声明</b>；
 * 上锁判定 {@code isLocked()} 与 {@link ILockableRegistry#lock()} 是一对（先能改，锁后不能改）。
 * {@code remove} 的键类型是 {@code ResourceLocation}（intermediary {@code class_2960}），不是 {@code ResourceKey}。
 */
public interface IForgeRegistryModifiable<V> extends IForgeRegistry<V> {

    void clear();

    V remove(class_2960 key);

    boolean isLocked();
}
