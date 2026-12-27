package net.minecraft.launchwrapper;

import java.io.File;
import java.util.List;

/**
 * 上游 {@code net.minecraft:launchwrapper:1.12} 的 {@code AlphaVanillaTweaker}：注册
 * {@code AlphaVanillaTweakInjector}，启动目标是该注入器的 {@code main}。
 *
 * <p>行为按上游 1.12 字节对齐：{@code acceptOptions} 只存参数表，{@code getLaunchArguments}
 * 原样返回参数表。
 */
public class AlphaVanillaTweaker implements ITweaker {

    private List<String> args;

    @Override
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        this.args = args;
    }

    @Override
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
        classLoader.registerTransformer("net.minecraft.launchwrapper.injector.AlphaVanillaTweakInjector");
    }

    @Override
    public String getLaunchTarget() {
        return "net.minecraft.launchwrapper.injector.AlphaVanillaTweakInjector";
    }

    @Override
    public String[] getLaunchArguments() {
        return this.args.toArray(new String[this.args.size()]);
    }
}
