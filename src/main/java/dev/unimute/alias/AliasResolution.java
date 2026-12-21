package dev.unimute.alias;

/**
 * 一次别名查询的三种结局。<b>三档互斥，没有第四档，也没有「默认」。</b>
 *
 * <p>为什么必须三档而不是「查到 / 查不到」：
 * <ul>
 *   <li>{@link Hit} —— 这一段写法我们认得，语义 id 与依据都在行里；</li>
 *   <li>{@link Miss} —— 我们没认出来，且<b>必须留一行</b>：写法坏了（拒绝）、表里没有、还是目标体系没有对应写法。
 *       把这三件事压成一个「查不到」，坏输入就会静默漏过；</li>
 *   <li>{@link NotAliased} —— 这一段写法根本不在别名的覆盖范围（原版命名空间、模组自有包名）。这不是未命中：
 *       玩家的存档里全是这一类，把它们算进命中率的分母，分母就成了噪声。它们单独计数、带原因，
 *       这样「无条件分母」与「被排除件数」能同时报出来。</li>
 * </ul>
 *
 * <p>sealed 是这条规矩的实现手段而不是风格：调用方 {@code switch} 到它时，三种结局都必须被写出来，
 * 少写一档编译不过（静态检查 SC007 也钉着这一点）。
 */
public sealed interface AliasResolution
        permits AliasResolution.Hit, AliasResolution.Miss, AliasResolution.NotAliased {

    /** 认出来了。{@code row} 带着语义 id 与来源依据。 */
    record Hit(AliasRow row) implements AliasResolution {}

    /** 没认出来；{@code miss} 必须被记进记录表并印出一行。 */
    record Miss(AliasMiss miss) implements AliasResolution {}

    /** 不在别名覆盖范围；{@code because} 是排除理由（报表里按它分组）。 */
    record NotAliased(SemanticKind kind, String name, String because) implements AliasResolution {}
}
