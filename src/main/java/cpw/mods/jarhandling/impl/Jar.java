package cpw.mods.jarhandling.impl;

import cpw.mods.jarhandling.SecureJar;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.util.List;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

/**
 * 上游 {@code securejarhandler} 的 {@code Jar}（{@code javap -p} 原文：
 * {@code public class cpw.mods.jarhandling.impl.Jar implements cpw.mods.jarhandling.SecureJar}）。
 *
 * <h2>对齐情况</h2>
 *
 * <p>语料里 {@code modernfix-5.28.9} 引用 {@code getManifest()} 与 {@code getManifestSigners()}。
 * 本宿主<b>不会把 {@code Jar} 实例交给任何模组</b>：模组通常从 Forge 的 mod 文件信息里取它，
 * 而那条链路是个 {@code SecureJar} 视图（由 {@code ModFile#getSecureJar()} 给），不是这个实现类。
 * 所以本类只提供类型与成员面，每个成员都抛 {@link UnsupportedOperationException}。
 *
 * <p>按定好的口径：**答不了的成员抛，不返回假值。** 返回 {@code null} 会让调用方以为「这个 jar 没有清单」，
 * 返回空数组会让它以为「这个 jar 未经签名」——而事实是「我们没这个对象」，三种结论完全不同。
 *
 * <p>实现 {@link SecureJar} 是上游形状的一部分：模组可能把它当 {@code SecureJar} 用
 * （`(SecureJar) jar`），少这一层 {@code implements} 会让那个转换在运行期 {@code ClassCastException}。
 */
public class Jar implements SecureJar {

    /**
     * 答不了的成员统一从这里抛：**带码**（{@code SHIM_MEMBER_UNIMPLEMENTED}），理由与成员名一起给出。
     *
     * <p>为什么码要进消息：调用方与报表按码聚合，「抛了但码在日志里查不到」与「没抛」在统计上同形。
     */
    private static UnsupportedOperationException noInstance(String member) {
        return new UnsupportedOperationException(
                SHIM_MEMBER_UNIMPLEMENTED + ": 本宿主不提供 securejarhandler 的 Jar 实例，模组的 " + member
                        + " 无处可答；返回 null/空值会被读成「这个 jar 确实如此」");
    }

    /** 垫片成员未实现的码：与 {@code CapabilityGapCodes} 同值，不在这里另起一个名字。 */
    static final String SHIM_MEMBER_UNIMPLEMENTED = dev.unimute.failure.CapabilityGapCodes.Code.SHIM_MEMBER_UNIMPLEMENTED.code();

    /** @throws UnsupportedOperationException 恒抛：本宿主不提供 {@code Jar} 实例 */
    public Manifest getManifest() {
        throw noInstance("getManifest()");
    }

    /** @throws UnsupportedOperationException 恒抛：本宿主不提供 {@code Jar} 实例 */
    public CodeSigner[] getManifestSigners() {
        throw noInstance("getManifestSigners()");
    }

    @Override
    public ModuleDataProvider moduleDataProvider() {
        throw noInstance("moduleDataProvider()");
    }

    @Override
    public Path getPrimaryPath() {
        throw noInstance("getPrimaryPath()");
    }

    @Override
    public Status verifyPath(Path path) {
        throw noInstance("verifyPath(...)");
    }

    @Override
    public Status getFileStatus(String path) {
        throw noInstance("getFileStatus(...)");
    }

    @Override
    public Attributes getTrustedManifestEntries(String path) {
        throw noInstance("getTrustedManifestEntries(...)");
    }

    @Override
    public boolean hasSecurityData() {
        throw noInstance("hasSecurityData()");
    }

    @Override
    public Set<String> getPackages() {
        throw noInstance("getPackages()");
    }

    @Override
    public List<Provider> getProviders() {
        throw noInstance("getProviders()");
    }

    @Override
    public String name() {
        throw noInstance("name()");
    }

    @Override
    public Path getPath(String first, String... more) {
        throw noInstance("getPath(...)");
    }

    @Override
    public Path getRootPath() {
        throw noInstance("getRootPath()");
    }

    // ---- securejarhandler 2.1.10 里 Jar 另有五个公开成员（javap -p 原文，逐个按上游描述符声明）----

    /**
     * 上游：{@code public URI getURI()}（access=1）。
     *
     * @throws UnsupportedOperationException 恒抛：本宿主不提供 {@code Jar} 实例
     */
    public java.net.URI getURI() {
        throw noInstance("getURI()");
    }

    /**
     * 上游：{@code public Optional<Path> findFile(String)}（access=1，{@code Optional} 是 {@code java.util} 的）。
     *
     * @throws UnsupportedOperationException 恒抛：本宿主不提供 {@code Jar} 实例
     */
    public java.util.Optional<Path> findFile(String path) {
        throw noInstance("findFile(String)");
    }

    /**
     * 上游：{@code public ModuleDescriptor computeDescriptor()}（access=1）。
     *
     * @throws UnsupportedOperationException 恒抛：本宿主不提供 {@code Jar} 实例
     */
    public java.lang.module.ModuleDescriptor computeDescriptor() {
        throw noInstance("computeDescriptor()");
    }

    /**
     * 上游：{@code public static CodeSigner[] verifyAndGetSigners(String, byte[])}（access=33，**static**）。
     *
     * <p>静态也要抛：它答的是「这段字节的签名者是谁」，而我们不做签名校验——返回空数组会被读成
     * 「签过、但没人签」，与本宿主的事实（没看）不同。
     *
     * @throws UnsupportedOperationException 恒抛：本宿主不校验签名
     */
    public static CodeSigner[] verifyAndGetSigners(String name, byte[] bytes) {
        throw noInstance("verifyAndGetSigners(String, byte[])");
    }

    /** 上游 {@code toString} 答的是这个 jar 的位置。我们没有实例可言，就如实说这一句——不抛（{@code toString} 抛会污染日志）。 */
    @Override
    public String toString() {
        return "unimute-shim:cpw.mods.jarhandling.impl.Jar（本宿主不提供 Jar 实例，" + SHIM_MEMBER_UNIMPLEMENTED + "）";
    }

    /**
     * 上游构造器：{@code (清单供给者, 描述符函数, 路径过滤器, 路径...)}。
     *
     * <p>upstream: cpw.mods.jarhandling.impl.Jar#&lt;init&gt;(Ljava/util/function/Supplier;Ljava/util/function/Function;Ljava/util/function/BiPredicate;[Ljava/nio/file/Path;)V
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）——本宿主不实例化 {@code Jar}。
     */
    public Jar(java.util.function.Supplier<Manifest> manifestSupplier,
            java.util.function.Function<java.nio.file.Path, String> nameFunction, java.util.function.BiPredicate filter,
            Path... paths) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar#<init>(Ljava/util/function/Supplier;Ljava/util/function/Function;Ljava/util/function/BiPredicate;[Ljava/nio/file/Path;)V");
    }

    /**
     * 上游 {@code Jar$JarModuleDataProvider}：把 {@code Jar} 当作 {@code ModuleDataProvider}。
     *
     * <p>upstream: cpw.mods.jarhandling.impl.Jar$JarModuleDataProvider（record {@code (Jar jar)}）
     *
     * <p>已实现：record 分量与访问器 {@code jar()}。
     * 未实现：{@code name}/{@code descriptor}/{@code uri}/{@code findFile}/{@code open}/{@code getManifest}/
     * {@code verifyAndGetSigners} —— 抛 {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。
     */
    record JarModuleDataProvider(Jar jar) implements SecureJar.ModuleDataProvider {

        @Override
        public String name() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#name()Ljava/lang/String;");
        }

        @Override
        public java.lang.module.ModuleDescriptor descriptor() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#descriptor()Ljava/lang/module/ModuleDescriptor;");
        }

        @Override
        public java.net.URI uri() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#uri()Ljava/net/URI;");
        }

        @Override
        public java.util.Optional<java.net.URI> findFile(String path) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#findFile(Ljava/lang/String;)Ljava/util/Optional;");
        }

        @Override
        public java.util.Optional<java.io.InputStream> open(String path) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#open(Ljava/lang/String;)Ljava/util/Optional;");
        }

        @Override
        public Manifest getManifest() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#getManifest()Ljava/util/jar/Manifest;");
        }

        @Override
        public CodeSigner[] verifyAndGetSigners(String name, byte[] bytes) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.Jar.JarModuleDataProvider#verifyAndGetSigners(Ljava/lang/String;[B)[Ljava/security/CodeSigner;");
        }
    }

    /** 上游 {@code Jar$StatusData}：签名校验状态 + 签名者。 */
    record StatusData(SecureJar.Status status, CodeSigner[] signers) {
    }

    /** 无参构造器（分配一个空壳用；本宿主不提供真的 SecureJar 实例，成员调用都带码拒绝）。 */
    Jar() {
    }
}
