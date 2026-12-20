package org.spongepowered.asm.mixin.throwables;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.throwables.MixinError}：
 * mixin 引擎的**不可恢复**失败（{@link Error} 一侧），与 {@link MixinException} 成一对。
 *
 * <h2>为什么这个类必须存在</h2>
 *
 * <p>模组写的是 {@code catch (MixinError e)}，而我们的 {@code InjectionError} 曾经直接继承
 * {@link Error}——那条 {@code catch} 在我们的运行期永远抓不到（父类型不同，字节码里的类型检查
 * 落在 {@code org/spongepowered/asm/mixin/throwables/MixinError} 上）。上游 `mixin-0.8.5` 的
 * {@code javap} 原文：
 *
 * <pre>
 * public class org.spongepowered.asm.mixin.throwables.MixinError extends java.lang.Error {
 *   public MixinError(); public MixinError(String); public MixinError(Throwable); public MixinError(String, Throwable);
 * }
 * </pre>
 *
 * <p>四个构造器逐字对齐上游，没有未实现成员。
 */
public class MixinError extends Error {

    private static final long serialVersionUID = 1L;

    public MixinError() {
        super();
    }

    public MixinError(String message) {
        super(message);
    }

    public MixinError(Throwable cause) {
        super(cause);
    }

    public MixinError(String message, Throwable cause) {
        super(message, cause);
    }
}
