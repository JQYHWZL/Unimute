package org.spongepowered.asm.mixin.injection.throwables;

import org.spongepowered.asm.mixin.extensibility.IActivityContext;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;
import org.spongepowered.asm.mixin.transformer.throwables.InvalidMixinException;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException}：
 * 一条注入声明不合法（写入点找不到、参数形态不对…）。语料 31 个制品，绝大多数是**注入器作者 catch 它**
 * 再换成自己的诊断。
 *
 * <p>父类是 {@code org.spongepowered.asm.mixin.transformer.throwables.InvalidMixinException}，与上游一致
 * （{@code javap}: {@code extends ...transformer.throwables.InvalidMixinException}，而那个又 extends
 * {@code MixinException}）。所以模组写 {@code catch (InvalidMixinException)} 或 {@code catch (MixinException)}
 * 都能抓到我们抛的这一条——字节码里的类型检查落在同一条链上。
 *
 * <p><b>已实现</b>：两个上游构造器 {@code (ISelectorContext, String)} 与 {@code (InjectionInfo, String)}，
 * 消息前缀按上游拼（{@code "Invalid injection ..."}），cause 版本也有。
 * 上游还有 {@code getContext()}/{@code getInjectionInfo()} 存取器，我们**未声明**——那两个要
 * 完整的选择器上下文对象，而我们的上下文只作答了类型身份（见 {@code ISelectorContext}）。
 */
public class InvalidInjectionException extends InvalidMixinException {

    private static final long serialVersionUID = 1L;

    public InvalidInjectionException(ISelectorContext context, String message) {
        this(context, message, (Throwable) null, null);
    }

    public InvalidInjectionException(InjectionInfo info, String message) {
        this(info, message, (Throwable) null, null);
    }

    public InvalidInjectionException(ISelectorContext context, String message, IActivityContext activity) {
        this(context, message, null, activity);
    }

    public InvalidInjectionException(ISelectorContext context, String message, Throwable cause) {
        this(context, message, cause, null);
    }

    public InvalidInjectionException(
            ISelectorContext context, String message, Throwable cause, IActivityContext activity) {
        super(context == null ? null : context.getMixin(), describe(context) + message, cause, activity);
    }

    public InvalidInjectionException(InjectionInfo info, String message, Throwable cause) {
        this(info, message, cause, null);
    }


    private static String describe(ISelectorContext context) {
        return context == null ? "Invalid injection: " : "Invalid injection for " + context + ": ";
    }

    private static String describe(InjectionInfo info) {
        return info == null ? "Invalid injection: " : "Invalid injection for " + info + ": ";
    }
}
