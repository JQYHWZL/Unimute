package dev.unimute.host.shims;

import java.util.List;

/**
 * {@link dev.unimute.host.LoaderIdentity} 的**零状态转口**：只为既有的 {@code import dev.unimute.host.shims.LoaderIdentity}
 * 还能编译而存在。
 *
 * <p><b>为什么它在这里、而且一个字段都没有</b>：版本声明表（{@code contracts/version-identity.json}）的读取与缓存
 * 只允许有一份，而缓存必须落在**应用加载器**定义的那一份上——{@code net/fabricmc/loader/api/FabricLoader}、
 * {@code dev.unimute.boot.ui.BootFailure} 这些调用方都由应用加载器定义，若它们指向一个由宿主加载器定义的同名类，
 * 同一个加载进程里就会长出第二份 {@code versions/lines/source} 缓存。所以实现搬去了应用侧的
 * {@link dev.unimute.host.LoaderIdentity}，这里只剩转发。
 *
 * <p><b>它是可删的</b>：删除前要先把引用它的用例（冻结清单里的 {@code LoaderIdentitySelfEvidenceTest}、
 * {@code BootFailureVersionTableTest}、{@code ContractShippingTest}、{@code VersionIdentityAbsentCodeTest}、
 * {@code VersionIdentityMcpPinnedToFmlloaderTest}、{@code HostProvidedDependenciesTest}）的 import 一起改到
 * {@code dev.unimute.host}——那是冻结批的活，所以这一笔先留一个不带状态的壳。
 */
public final class LoaderIdentity {

    /** 见 {@link dev.unimute.host.LoaderIdentity#CONTRACT}：同一个常量，不另写一份字面量。 */
    public static final String CONTRACT = dev.unimute.host.LoaderIdentity.CONTRACT;

    /** 见 {@link dev.unimute.host.LoaderIdentity#PROPERTY}。 */
    public static final String PROPERTY = dev.unimute.host.LoaderIdentity.PROPERTY;

    private LoaderIdentity() {}

    public static String minecraft() {
        return dev.unimute.host.LoaderIdentity.minecraft();
    }

    public static String versionOf(String id) {
        return dev.unimute.host.LoaderIdentity.versionOf(id);
    }

    public static String lineOf(String id) {
        return dev.unimute.host.LoaderIdentity.lineOf(id);
    }

    public static List<String> identities() {
        return dev.unimute.host.LoaderIdentity.identities();
    }

    public static String source() {
        return dev.unimute.host.LoaderIdentity.source();
    }

    public static void reload() {
        dev.unimute.host.LoaderIdentity.reload();
    }

    public static String where() {
        return dev.unimute.host.LoaderIdentity.where();
    }
}
