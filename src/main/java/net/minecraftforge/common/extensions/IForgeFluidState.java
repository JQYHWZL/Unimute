package net.minecraftforge.common.extensions;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeFluidState}。
 *
 * <h2>为什么这个类型必须存在（本轮补它的唯一理由）</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}，
 * 79 行里的一行）。类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}——
 * **这是另一位在 CI 上撞到的那一类**，所以先补类型。
 *
 * <h2>成员级面：本轮不声明</h2>
 *
 * <p>上游成员：`getExplosionResistance`/`getFluidType`/`move`/`canConvertToSource`/`supportsBoating`/`shouldUpdateWhileBoating` 等 default。
 * 这些 default 的**方法体**都依赖原版内部（父类实例、方块状态、流体类型…），本仓没有成员级基线可依，
 * 按「不许编」的口径**一条都不声明**：调用即 {@code NoSuchMethodError}，比返回一个算错的默认值安全。
 *
 * <p>成员级对齐是下一轮的事：需要先在 {@code libs/shim-upstream-surface-*.tsv.gz} 里为这些类生成 MEMBER 行
 * （它们目前不在语料缺口的 86 条里，所以没有现成的行），再逐条按上游正文实现。
 */
public interface IForgeFluidState {
}
