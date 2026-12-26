package net.neoforged.neoforge.common.extensions;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.neoforge.common.extensions.IOwnedSpawner}（由刷怪器/试炼刷怪器实现）。
 *
 * <p>{@link #getOwner()}：返回拥有这个刷怪器的方块实体或实体（{@code MobSpawnerBlockEntity} /
 * {@code MinecartSpawner} / {@code TrialSpawnerBlockEntity}），没有拥有者时为 {@code null}；
 * {@code FinalizeSpawnEvent} 的最后一个构造参数就是它。
 *
 * <p>未实现：上游用 Mixin 把该接口注入 {@code BaseSpawner}/{@code TrialSpawner}；我们还没有对应的注入，
 * 因此宿主侧的原版刷怪器实例不实现这个方法（模组自己实现该接口时按此签名编译通过）。
 */
public interface IOwnedSpawner {

    @org.jetbrains.annotations.Nullable
    com.mojang.datafixers.util.Either<net.minecraft.class_2586, net.minecraft.class_1297> getOwner();
}
