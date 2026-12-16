package net.minecraftforge.registries;

/**
 * 可上锁的注册表（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.registries.ILockableRegistry}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…ILockableRegistry'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：一个抽象成员 {@code lock()}，<b>全部声明</b>。
 * 上锁之后注册表不再接受新条目——这条语义由持有者实现，接口本身只声明能力。
 * 9 条版本线上成员名集合一致（{@code names_verdict=ALL_LINES_SAME}）。
 */
public interface ILockableRegistry {

    void lock();
}
