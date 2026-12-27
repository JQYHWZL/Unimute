package net.minecraftforge.fml.loading;

import net.minecraftforge.api.distmarker.Dist;

/**
 * Forge 的加载器环境常量（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，
 * 静态初始化的四条赋值按 {@code javap -p -c} 的 {@code static {}} 逐条对齐）。
 *
 * <p>上游 {@code static {}} 依次是：
 * {@code dist = FMLLoader.getDist();}、{@code naming = FMLLoader.getNaming();}、
 * {@code production = FMLLoader.isProduction() || System.getProperties().containsKey("production");}、
 * {@code secureJarsEnabled = FMLLoader.isSecureJarEnabled();}。四条全部按原样实现。
 *
 * <p><b>未实现</b>：{@code setupInteropEnvironment(cpw.mods.modlauncher.api.IEnvironment)}——参数类型属于
 * ModLauncher，我们运行期没有它（唯一主导原则：上游加载器不进运行期）。这条是上游给
 * TransformationService 回调的入口，不是模组会调的面。
 *
 * <p><b>与上游的形态差异</b>：上游这四个字段在 {@code onInitialLoad} 之前是 {@code null}/{@code false}；
 * 我们是常量式初始化（没有「加载开始之前」这个阶段）。字段本身、类型、可见性、{@code final} 与上游一致，
 * 模组读字段看到的形态不变。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class FMLEnvironment {

    /** 侧别：{@code FMLLoader.getDist()}（当前恒 {@link Dist#CLIENT}）。 */
    public static final Dist dist = FMLLoader.getDist();

    /** 运行期命名空间：{@code FMLLoader.getNaming()}（当前恒 {@code intermediary}）。 */
    public static final String naming = FMLLoader.getNaming();

    /** 是否生产运行期；{@code -Dproduction} 也认（上游同一句）。 */
    public static final boolean production =
            FMLLoader.isProduction() || System.getProperties().containsKey("production");

    /** 安全 jar 是否启用；上游{@code isSecureJarEnabled()} 恒 {@code true}。 */
    public static final boolean secureJarsEnabled = FMLLoader.isSecureJarEnabled();

    public FMLEnvironment() {}

    /**
     * 上游 {@code FMLEnvironment.Keys}：只登记一个 {@code LOCATORCLASSLOADER} 键
     * （{@code IEnvironment.buildKey("LOCATORCLASSLOADER", ClassLoader.class)}）。
     */
    public static class Keys {
        public static final java.util.function.Supplier<cpw.mods.modlauncher.api.TypesafeMap.Key<ClassLoader>> LOCATORCLASSLOADER =
                cpw.mods.modlauncher.api.IEnvironment.buildKey("LOCATORCLASSLOADER", ClassLoader.class);
    }
}
