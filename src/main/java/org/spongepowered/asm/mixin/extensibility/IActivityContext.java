package org.spongepowered.asm.mixin.extensibility;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.extensibility.IActivityContext}：
 * 失败发生时的「活动上下文」（哪一步、哪一段，逐层包着打出来）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface IActivityContext {
 *   String toString(String prefix); IActivity begin(String, Object...); IActivity begin(String); void clear();
 *   interface IActivity { void next(String, Object...); void next(String); void end();
 *                        void append(String, Object...); void append(String); }
 * }
 * </pre>
 *
 * <p>它是 {@code InvalidMixinException}/{@code InvalidInjectionException} 一族构造器的参数类型——
 * 模组在诊断代码里会自己造一个实现传进来，所以这个类型必须存在且名字一致。
 *
 * <p>本宿主不复刻这套活动栈（我们的归因在 {@code dev.unimute.failure/**}），所以缺少**实现方**，
 * 接口本身逐条对齐，没有未声明成员。
 */
public interface IActivityContext {

    /** 上游原样：把上下文打成一串（{@code prefix} 是行首）。 */
    String toString(String prefix);

    IActivity begin(String description, Object... args);

    IActivity begin(String description);

    void clear();

    /** 一层活动：进/出/附加。 */
    interface IActivity {

        void next(String description, Object... args);

        void next(String description);

        void end();

        void append(String message, Object... args);

        void append(String message);
    }
}
