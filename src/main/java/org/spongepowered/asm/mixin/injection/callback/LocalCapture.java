package org.spongepowered.asm.mixin.injection.callback;

/**
 * {@code @Inject(locals = …)} 的捕获模式：宿主运行期的 Mixin 类型垫片。
 *
 * <p>为什么由我们提供：Fabric/Forge 的 jar 不进运行期 classpath，而模组字节码里
 * {@code @Inject(locals = LocalCapture.CAPTURE_FAILHARD)} 是对这个枚举常量的<b>符号引用</b>。
 * 宿主里没有它，那个混入类的常量池就有一条解析不了的项，整类 {@code defineClass} 失败——
 * 一个合法的模组会在链接期被拒，而栈上只有 {@code NoClassDefFoundError}。45 件语料里这个类被引用 201 处。
 *
 * <h2>上游 0.8.5（{@code mixin-0.8.5.jar}，{@code javap -p -c} 逐条抄）</h2>
 *
 * <p><b>常量表与顺序</b>（{@code ordinal} 是公开面的一部分：模组可能把它序列化进配置，顺序不许动）：
 * <ol>
 *   <li>{@code NO_CAPTURE(false, false)}——缺省值，不捕获、不打印；</li>
 *   <li>{@code PRINT(false, true)}——只把落点处的局部变量表打印出来；</li>
 *   <li>{@code CAPTURE_FAILSOFT(true, false)}；</li>
 *   <li>{@code CAPTURE_FAILHARD(true, false)}；</li>
 *   <li>{@code CAPTURE_FAILEXCEPTION(true, false)}——0.8.4 起新增，与 {@code FAILHARD} 的差别不在枚举里
 *       （两者字段相同），而在上游 {@code InjectorOptions}/{@code CallbackInjector} 生成桩方法时的处置。</li>
 * </ol>
 *
 * <p><b>已实现</b>：五个常量、包可见的 {@code isCaptureLocals()}（{@code javap}:{@code boolean isCaptureLocals()}）、
 * 包可见的 {@code isPrintLocals()}，以及两个 {@code private final boolean} 字段。{@code values()}/{@code valueOf(String)}
 * 由 {@link Enum} 自动提供，与上游同形。
 *
 * <p><b>未实现</b>：无（本类上游只有这些成员）。上游没有 public 方法，所以本类也不给；
 * 仓内自己那一份捕获模式模型是 {@code dev.unimute.inject.LocalsCapture}，两者按名称一一对应，
 * 换名字的地方只有一处（注解解析），不在这条链接链上。
 *
 * <p>语义不做「能加载就行」的简化：把 {@code CAPTURE_*} 折成同一个布尔会让「签名对不上时软失败 / 硬失败 /
 * 生成必抛桩」三种结局在变换层重新分叉——那正是上游用三个常量分开表达的东西。
 */
public enum LocalCapture {

    NO_CAPTURE(false, false),
    PRINT(false, true),
    CAPTURE_FAILSOFT(true, false),
    CAPTURE_FAILHARD(true, false),
    CAPTURE_FAILEXCEPTION(true, false);

    private final boolean captureLocals;
    private final boolean printLocals;

    LocalCapture(boolean captureLocals, boolean printLocals) {
        this.captureLocals = captureLocals;
        this.printLocals = printLocals;
    }

    /** 要不要把局部变量帧传进处理器（{@code CAPTURE_*} 三项为真）。与上游同为包可见。 */
    boolean isCaptureLocals() {
        return this.captureLocals;
    }

    /** 只打印不注入（{@code PRINT}）。与上游同为包可见。 */
    boolean isPrintLocals() {
        return this.printLocals;
    }
}
