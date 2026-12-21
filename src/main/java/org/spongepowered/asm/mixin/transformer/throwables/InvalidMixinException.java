package org.spongepowered.asm.mixin.transformer.throwables;

import org.spongepowered.asm.mixin.extensibility.IActivityContext;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.refmap.IMixinContext;
import org.spongepowered.asm.mixin.throwables.MixinException;

/**
 * 机械移植自 Mixin 0.8.5 的
 * {@code org.spongepowered.asm.mixin.transformer.throwables.InvalidMixinException}：
 * 一个 mixin 类整体不可用（配置错、目标类不对……）时抛它。
 *
 * <h2>为什么这个类必须存在</h2>
 *
 * <p>上游 {@code InvalidInjectionException} 的父类是它，不是 {@code MixinException}：
 *
 * <pre>
 * public class ...InvalidMixinException extends ...MixinException
 * public class ...injection.throwables.InvalidInjectionException extends ...transformer.throwables.InvalidMixinException
 * </pre>
 *
 * <p>模组写 {@code catch (InvalidMixinException e)} 时，字节码里检查的就是这个类型；我们曾经让
 * {@code InvalidInjectionException} 直接挂 {@code MixinException}，那条 catch 在我们的运行期抓不到。
 *
 * <p><b>已实现</b>：上游 12 个构造器（{@code IMixinInfo}/{@code IMixinContext} ×
 * {@code String}/{@code Throwable} × 有无 {@code IActivityContext}）与 {@link #getMixin()}。
 * 消息前缀按上游「mixin 名 + ": " + message」拼；活动上下文本身不参与消息（上游只在
 * {@code toString(prefix)} 里用它，我们不复刻那套栈，见 {@code IActivityContext} 的注释）。
 */
public class InvalidMixinException extends MixinException {

    private static final long serialVersionUID = 1L;

    private final IMixinInfo mixin;

    public InvalidMixinException(IMixinInfo mixin, String message) {
        this(mixin, message, null, null);
    }

    public InvalidMixinException(IMixinInfo mixin, String message, IActivityContext activity) {
        this(mixin, message, null, activity);
    }

    public InvalidMixinException(IMixinContext context, String message) {
        this(context == null ? null : context.getMixin(), message, null, null);
    }

    public InvalidMixinException(IMixinContext context, String message, IActivityContext activity) {
        this(context == null ? null : context.getMixin(), message, null, activity);
    }

    public InvalidMixinException(IMixinInfo mixin, Throwable cause) {
        this(mixin, describeCause(cause), cause, null);
    }

    public InvalidMixinException(IMixinInfo mixin, Throwable cause, IActivityContext activity) {
        this(mixin, describeCause(cause), cause, activity);
    }

    public InvalidMixinException(IMixinContext context, Throwable cause) {
        this(context == null ? null : context.getMixin(), cause, null);
    }

    public InvalidMixinException(IMixinContext context, Throwable cause, IActivityContext activity) {
        this(context == null ? null : context.getMixin(), cause, activity);
    }

    public InvalidMixinException(IMixinInfo mixin, String message, Throwable cause) {
        this(mixin, message, cause, null);
    }

    public InvalidMixinException(IMixinInfo mixin, String message, Throwable cause, IActivityContext activity) {
        super(describe(mixin, message), cause);
        this.mixin = mixin;
    }

    public InvalidMixinException(IMixinContext context, String message, Throwable cause) {
        this(context == null ? null : context.getMixin(), message, cause, null);
    }

    public InvalidMixinException(IMixinContext context, String message, Throwable cause, IActivityContext activity) {
        this(context == null ? null : context.getMixin(), message, cause, activity);
    }

    /** 上游原样：出问题的那一个 mixin。 */
    public IMixinInfo getMixin() {
        return this.mixin;
    }

    private static String describeCause(Throwable cause) {
        return cause == null ? "" : String.valueOf(cause);
    }

    private static String describe(IMixinInfo mixin, String message) {
        return (mixin != null ? mixin.getName() : "<null>") + ": " + message;
    }
}
