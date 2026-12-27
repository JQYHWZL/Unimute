package net.minecraft.launchwrapper.injector;

/**
 * 上游 {@code net.minecraft:launchwrapper:1.12} 的 {@code AlphaVanillaTweakInjector$2} 匿名类
 * （jar sha256=57f402b626d16cc2705bf2a37add7adbb074f0ca3b3102fa6e23aa303dae682f）的公开面。
 *
 * <p>它属于 alpha 版 Minecraft 的注入链；我们的目标版本是 1.20.1，不提供该启动链，
 * 调用即按既定口径带码拒绝，不返回假值。
 */
public class AlphaVanillaTweakInjector$2 {

    public void run() {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " owner=net.minecraft.launchwrapper.injector.AlphaVanillaTweakInjector$2"
                        + " member=run()V capability=no-alpha-injector");
    }
}
