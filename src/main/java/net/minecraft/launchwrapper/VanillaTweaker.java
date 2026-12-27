package net.minecraft.launchwrapper;

import java.io.File;
import java.util.List;

/**
 * 上游 {@code net.minecraft:launchwrapper:1.12} 的 {@code VanillaTweaker}：把 {@code VanillaTweakInjector}
 * 注册进类加载器，并把启动目标指到 {@code net.minecraft.client.Minecraft}。
 *
 * <p>行为按上游 1.12 字节对齐：{@code acceptOptions} 只存参数表，{@code injectIntoClassLoader}
 * 注册变换器，{@code getLaunchArguments} 原样返回参数表。
 */
public class VanillaTweaker implements ITweaker {

    private List<String> args;

    @Override
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        this.args = args;
    }

    @Override
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
        classLoader.registerTransformer("net.minecraft.launchwrapper.injector.VanillaTweakInjector");
    }

    @Override
    public String getLaunchTarget() {
        return "net.minecraft.client.Minecraft";
    }

    @Override
    public String[] getLaunchArguments() {
        return this.args.toArray(new String[this.args.size()]);
    }
}
