package dev.unimute.host;

/**
 * 宿主内部那几个**系统属性名**的公共出口：只出口名字，不出口实现。
 *
 * <h2>为什么要有这么一个类</h2>
 *
 * <p>看门狗转储（{@code boot/watchdog/Watchdog}）要在崩溃报告里印出「这次启动的这些开关各是什么值」，
 * 其中 {@code unimute.modMappings} 的定义方是 {@link ModByteProjection}——那是宿主内部的**实现类**，
 * 包内可见，`boot/**` 读不到。两条路都不能走：
 *
 * <ul>
 *   <li>把 {@code ModByteProjection} 改成 public：为了一个字符串把整个宿主内部面暴露给启动器层；</li>
 *   <li>在 {@code Watchdog} 里再写一遍字面量：名字从此两处，改一处就静默漂移——而看门狗转储正是
 *       事后**唯一**的证据，它印出的那一格写错等于证据写错。</li>
 * </ul>
 *
 * <p>所以名字在这里出口一次：实现类引用它，启动器也引用它，两边同源，而实现类仍是包内可见。
 * **本类只放常量，不放逻辑**；新增一个名字要有第二个包真的要用它，否则别搬进来。
 */
public final class HostProperties {

    /** 模组字节投影用的映射表位置（{@code -Dunimute.modMappings}）。 */
    public static final String MOD_MAPPINGS = "unimute.modMappings";

    private HostProperties() {
    }
}
