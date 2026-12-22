package dev.unimute.inject.at;

/**
 * Access Transformer 用到的那几个码：<b>唯一登记点</b>。
 *
 * <p>归属写死在这里是有意的：
 * <ul>
 *   <li>{@link #TARGET_ABSENT}（已登记在 {@code CapabilityGapCodes}）：规则解析成功、目标类/成员
 *       在宿主里不存在。归加载器自己的问题——该在的类没在，是我们发出去的面缺东西或投影表缺行，不是模组写错。
 *       产出点：{@link AccessTransformerEngine#install}（类级）与 {@link AccessTransformerProgram}
 *       （成员级：规则在这份字节里没命中）。</li>
 *   <li>{@link #SOURCE_MISSING}：随加载器发布的那份 Forge widening 集没读到。已登记在
 *       {@code CapabilityGapCodes.ACCESS_TRANSFORMER_SOURCE_MISSING}。</li>
 *   <li>语法错误的归属码是 {@code MOD_DEFECT}，唯一登记点是
 *       {@link AccessTransformerParser.Defect#CODE}（同一个码不许在两个文件里各定义一次）。</li>
 * </ul>
 */
public final class AccessTransformerCodes {

    /** 目标类/成员不存在（加载器自己的问题）：登记在 {@code CapabilityGapCodes.ACCESS_TRANSFORMER_TARGET_ABSENT}。 */
    public static final String TARGET_ABSENT =
            dev.unimute.failure.CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code();

    /** 随加载器发布的 Forge AT 数据资产没读到（已登记）。 */
    public static final String SOURCE_MISSING =
            dev.unimute.failure.CapabilityGapCodes.Code.ACCESS_TRANSFORMER_SOURCE_MISSING.code();

    /**
     * 一条规则在某一跳上判不完：名字翻不过去，或者**没写描述符而同名成员不止一个**（判不出指的是哪个）。
     *
     * <p>已登记在 {@code CapabilityGapCodes.ACCESS_TRANSFORMER_UNRESOLVED}。歧义落在这一档而不是
     * {@link #TARGET_ABSENT}：目标明明存在（还可能有两条），我们只是没法按名字定下是哪一条——
     * 「我们没判完」与「查完了没有」是两件事，处置也不同（前者补描述符，后者只能跳过）。
     */
    public static final String UNRESOLVED =
            dev.unimute.failure.CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code();

    private AccessTransformerCodes() {}
}
