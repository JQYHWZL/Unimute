package org.spongepowered.asm.mixin.injection.selectors;

import org.spongepowered.asm.mixin.throwables.MixinException;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.InvalidSelectorException}：
 * 选择器写法不合法时抛的异常。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public class org.spongepowered.asm.mixin.injection.selectors.InvalidSelectorException
 *     extends org.spongepowered.asm.mixin.throwables.MixinException {
 *   public org.spongepowered.asm.mixin.injection.selectors.InvalidSelectorException(java.lang.String);
 *   public org.spongepowered.asm.mixin.injection.selectors.InvalidSelectorException(java.lang.Throwable);
 *   public org.spongepowered.asm.mixin.injection.selectors.InvalidSelectorException(
 *       java.lang.String, java.lang.Throwable);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：三个构造器，父类 {@link MixinException}（本仓已有）。<b>没实现</b>：无。
 */
public class InvalidSelectorException extends MixinException {

    private static final long serialVersionUID = 1L;

    public InvalidSelectorException(String message) {
        super(message);
    }

    public InvalidSelectorException(Throwable cause) {
        super(cause);
    }

    public InvalidSelectorException(String message, Throwable cause) {
        super(message, cause);
    }
}
