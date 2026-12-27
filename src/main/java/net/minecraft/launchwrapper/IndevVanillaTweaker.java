package net.minecraft.launchwrapper;

import java.io.File;
import java.util.List;

/**
 * 上游 {@code net.minecraft:launchwrapper:1.12} 的 {@code IndevVanillaTweaker}：注册
 * {@code IndevVanillaTweakInjector}，启动目标指到 {@code AlphaVanillaTweakInjector}（上游字节如此）。
 *
 * <p>行为按上游 1.12 字节对齐：{@code acceptOptions} 只存参数表，{@code getLaunchArguments}
 * 原样返回参数表。
 */
public class IndevVanillaTweaker implements ITweaker {

    private List<String> args;

    @Override
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        this.args = args;
    }

    @Override
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
        classLoader.registerTransformer("net.minecraft.launchwrapper.injector.IndevVanillaTweakInjector");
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
