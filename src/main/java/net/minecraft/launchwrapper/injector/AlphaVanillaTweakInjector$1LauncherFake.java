package net.minecraft.launchwrapper.injector;

/**
 * 上游 {@code net.minecraft:launchwrapper:1.12} 的 {@code AlphaVanillaTweakInjector$1LauncherFake}
 * （jar sha256=57f402b626d16cc2705bf2a37add7adbb074f0ca3b3102fa6e23aa303dae682f）的公开面。
 *
 * <p>它属于 alpha 版 Minecraft 的注入链；我们的目标版本是 1.20.1，不提供该启动链，
 * 调用即按既定口径带码拒绝，不返回假值。
 */
public class AlphaVanillaTweakInjector$1LauncherFake {

    public void appletResize(int a0, int a1) {
        throw refuse("appletResize(II)V");
    }

    public java.net.URL getCodeBase() {
        throw refuse("getCodeBase()Ljava/net/URL;");
    }

    public java.net.URL getDocumentBase() {
        throw refuse("getDocumentBase()Ljava/net/URL;");
    }

    public String getParameter(String a0) {
        throw refuse("getParameter(Ljava/lang/String;)Ljava/lang/String;");
    }

    public boolean isActive() {
        throw refuse("isActive()Z");
    }

    private static UnsupportedOperationException refuse(String member) {
        return new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " owner=net.minecraft.launchwrapper.injector.AlphaVanillaTweakInjector$1LauncherFake"
                        + " member=" + member + " capability=no-alpha-injector");
    }
}
