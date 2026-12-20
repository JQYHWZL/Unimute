package org.spongepowered.asm.util;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.ITokenProvider}：
 * 「把 {@code <token>} 这样的占位符换成值」的提供方（{@code MixinEnvironment} 就是它的实现）。
 *
 * <p>上游 {@code javap} 原文：{@code public abstract java.lang.Integer getToken(java.lang.String)}。
 * 返回值 {@code Integer} 而不是 {@code int}，因为「这个 token 我不认识」是一条真实答案（{@code null}）。
 *
 * <p>没有未实现成员：本接口只有一个方法。实现方是 {@code MixinEnvironment#getToken}。
 */
public interface ITokenProvider {

    /**
     * 上游原样：{@code tokenSource} 的取值，不认识时 {@code null}。
     *
     * @param tokenSource token 名（不含尖括号）
     * @return 值，或 {@code null} 表示「没有这个 token」
     */
    Integer getToken(String tokenSource);
}
