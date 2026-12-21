package org.spongepowered.asm.mixin.injection.throwables;

import org.spongepowered.asm.mixin.throwables.MixinError;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.throwables.InjectionError}：
 * 注入流程里的**不可恢复**错误（{@link Error} 一侧），上游在「写入点已不可信」时抛它。
 *
 * <p>父类是 {@link MixinError}，与上游一致（{@code javap}: {@code extends
 * org.spongepowered.asm.mixin.throwables.MixinError}）。模组写 {@code catch (MixinError)}
 * 与 {@code catch (MixinException)} 里只有前者能抓到它——这正是上游的形态，我们照抄。
 *
 * <p>四个构造器与上游一致。语义即消息 + cause，没有未实现成员。
 */
public class InjectionError extends MixinError {

    private static final long serialVersionUID = 1L;

    public InjectionError() {
        super();
    }

    public InjectionError(String message) {
        super(message);
    }

    public InjectionError(Throwable cause) {
        super(cause);
    }

    public InjectionError(String message, Throwable cause) {
        super(message, cause);
    }
}
