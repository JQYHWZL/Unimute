package net.minecraft.launchwrapper;

import java.io.File;
import java.util.List;

/**
 * 启动期的「Tweaker」扩展点：launchwrapper 用它给加载器加自定义启动阶段。
 *
 * <p>上游：{@code net.minecraft:launchwrapper:1.12}。Mixin 的 {@code MixinTweaker} 与
 * {@code EnvironmentStateTweaker} 都实现这个接口，所以这四个方法对模组侧是真实引用面。
 *
 * <h2>已实现（签名逐字对齐上游）</h2>
 * <ul>
 *   <li>{@code acceptOptions(List<String> args, File gameDir, File assetsDir, String profile)}</li>
 *   <li>{@code injectIntoClassLoader(LaunchClassLoader classLoader)}</li>
 *   <li>{@code getLaunchTarget()}</li>
 *   <li>{@code getLaunchArguments()}</li>
 * </ul>
 *
 * <h2>未实现</h2>
 * <ul>
 *   <li>无。这是纯接口；实现方负责体，我们自己的 {@code MixinTweaker} 一律抛拒绝桩。</li>
 * </ul>
 */
public interface ITweaker {

    /**
     * 解析启动参数。
     *
     * @param args    交给 tweaker 的命令行剩余参数（可为空表，不可为 {@code null}）
     * @param gameDir 游戏目录；上游允许为 {@code null}（表示沿用默认）
     * @param assetsDir 资源目录；上游允许为 {@code null}
     * @param profile 启动配置名；上游允许为 {@code null}
     */
    void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile);

    /**
     * 把自己接进类加载器。
     *
     * @param classLoader 上游传的是 {@link LaunchClassLoader} 本身，不是父加载器
     */
    void injectIntoClassLoader(LaunchClassLoader classLoader);

    /** 主类名（内部名形态，例如 {@code net.minecraft.client.main.Main}）。 */
    String getLaunchTarget();

    /** 追加给主类的参数。 */
    String[] getLaunchArguments();
}
