package org.spongepowered.asm.mixin.injection.modify;

import org.spongepowered.asm.mixin.throwables.MixinException;

/**
 * 机械移植自 Mixin 0.8.5 的
 * {@code org.spongepowered.asm.mixin.injection.modify.InvalidImplicitDiscriminatorException}：
 * {@code @ModifyVariable} 没法从方法体推断出该改哪个局部变量时抛它（上游要求模组显式写 {@code ordinal}）。
 *
 * <p>父类是 {@link MixinException}，**不是** {@code InvalidInjectionException}——上游这样声明
 * （{@code javap}: {@code extends org.spongepowered.asm.mixin.throwables.MixinException}），
 * 所以模组里 {@code catch (InvalidInjectionException)} 不会抓到它，我们照抄，不擅自收窄成更具体的父类。
 *
 * <p>语义即消息 + cause，没有未实现成员。
 */
public class InvalidImplicitDiscriminatorException extends MixinException {

    private static final long serialVersionUID = 1L;

    public InvalidImplicitDiscriminatorException(String message) {
        super(message);
    }

    public InvalidImplicitDiscriminatorException(String message, Throwable cause) {
        super(message, cause);
    }
}
