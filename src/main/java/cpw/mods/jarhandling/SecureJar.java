package cpw.mods.jarhandling;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.net.URI;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

/**
 * 上游 {@code securejarhandler}（Forge 1.20.1 附带的那一版）的 {@code SecureJar}。
 *
 * <h2>为什么由我们自己实现</h2>
 *
 * <p>唯一主导原则：Forge 的 {@code securejarhandler} / {@code bootstraplauncher} jar <b>不进运行期
 * classpath</b>，但它们定义的类型必须存在，因为模组字节码的描述符里带着它们。语料里有 3 件制品引用本类
 * （{@code Patchouli-1.20.1-85-FORGE}、{@code architectury-9.2.14-forge} 调 {@code getRootPath()}，
 * {@code PuzzlesLib-v8.1.36-1.20.1-Forge} 调 {@code moduleDataProvider().uri()}）。
 *
 * <h2>公开面（上游 {@code javap -p -s} 原文，18 个成员）</h2>
 *
 * <p>本接口按上游顺序声明：{@code moduleDataProvider}、{@code getPrimaryPath}、{@code getManifestSigners}、
 * {@code verifyPath}、{@code getFileStatus}、{@code getTrustedManifestEntries}、{@code hasSecurityData}、
 * 六个静态 {@code from(...)}、{@code getPackages}、{@code getProviders}、{@code name}、{@code getPath}、
 * {@code getRootPath}。嵌套 {@link Status}、{@link Provider}、{@link ModuleDataProvider} 同形。
 *
 * <p><b>静态 {@code from(...)} 六个重载不在这里声明</b>：它们要 {@code cpw.mods.jarhandling.JarMetadata}
 * 与「从一个路径集装配一个 jar」的实现，而本宿主不装配 jar（制品是宿主按台账直接打开的）。
 * 少声明的后果是调用方得到 {@code NoSuchMethodError}（明确），多声明一个只能抛的实现没有收益。
 *
 * <h2>实例由 {@code net.minecraftforge.fml.loading.moddiscovery.ModFile#getSecureJar()} 交出</h2>
 *
 * <p>它给的是那个真实 jar 的视图：根路径就是 jar、模块 URI 是 jar 文件系统的根目录 URI、
 * 包集合与 provider 列表都从真实条目读。签名类成员（{@link #getManifestSigners()}、
 * {@link #verifyPath(Path)}、{@link #getFileStatus(String)}、{@link #getTrustedManifestEntries(String)}、
 * {@link #hasSecurityData()}）在我们这里一律抛：本宿主不做签名校验，答 {@code null}/{@code false}
 * 会被读成「验证过、没有签名问题」。
 */
public interface SecureJar {

    // ---- 上游的六个静态工厂（javap -p 原文，securejarhandler 2.1.10，全部 access=137 = public static）----
    //
    // 全部恒抛：本宿主不提供 SecureJar 实例（我们的 jar 走自己的类加载器，没有 securejarhandler 的
    // Jar/签名/模块三层）。返回 null 会被读成「这个 jar 没有模块数据」，与「我们没这个对象」是两件事。
    // 形参按上游**擦除后**的类型声明（Supplier/Function/BiPredicate 均为通配），描述符逐字节一致。

    /**
     * {@code from(Path...)}。
     *
     * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）
     */
    static SecureJar from(java.nio.file.Path... paths) {
        throw fromUnavailable("from(Path...)");
    }

    /**
     * {@code from(BiPredicate, Path...)}。
     *
     * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）
     */
    static SecureJar from(java.util.function.BiPredicate filter, java.nio.file.Path... paths) {
        throw fromUnavailable("from(BiPredicate, Path...)");
    }

    /**
     * {@code from(Function, Path...)}。
     *
     * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）
     */
    static SecureJar from(java.util.function.Function metadataReader, java.nio.file.Path... paths) {
        throw fromUnavailable("from(Function, Path...)");
    }

    /**
     * {@code from(Function, BiPredicate, Path...)}。
     *
     * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）
     */
    static SecureJar from(java.util.function.Function metadataReader, java.util.function.BiPredicate filter,
            java.nio.file.Path... paths) {
        throw fromUnavailable("from(Function, BiPredicate, Path...)");
    }

    /**
     * {@code from(Supplier, Function, Path...)}。
     *
     * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）
     */
    static SecureJar from(java.util.function.Supplier pathSupplier, java.util.function.Function metadataReader,
            java.nio.file.Path... paths) {
        throw fromUnavailable("from(Supplier, Function, Path...)");
    }

    /**
     * {@code from(Supplier, Function, BiPredicate, Path...)}。
     *
     * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）
     */
    static SecureJar from(java.util.function.Supplier pathSupplier, java.util.function.Function metadataReader,
            java.util.function.BiPredicate filter, java.nio.file.Path... paths) {
        throw fromUnavailable("from(Supplier, Function, BiPredicate, Path...)");
    }

    /**
     * 六个工场共用的一处拒绝：理由与成员名一起给出，**码在前**。
     *
     * <p>码直接内联引用（不在接口上放一个 public 字段）：接口的字段是可见面的一部分，
     * 声明出来会被「上游有、我们有」的比对算成 {@code EXTRA}——多一个上游没有的公开常量，
     * 与少一个成员一样会让模组按不存在的形状走分支。
     */
    private static UnsupportedOperationException fromUnavailable(String member) {
        return new UnsupportedOperationException(
                dev.unimute.failure.CapabilityGapCodes.Code.SHIM_MEMBER_UNIMPLEMENTED.code()
                        + ": 本宿主不提供 SecureJar 实例，" + member
                        + " 无处可答；返回 null 会被读成「这个 jar 没有模块数据」");
    }

    /** 该 jar 的模块数据提供者。 */
    ModuleDataProvider moduleDataProvider();

    /** 主路径（上游语义：这个 jar 在磁盘上的那一份）。 */
    Path getPrimaryPath();

    /**
     * 清单签名者。
     *
     * @throws UnsupportedOperationException 实现方恒抛：本宿主不校验签名
     */
    CodeSigner[] getManifestSigners();

    /**
     * 校验一个路径的签名状态。
     *
     * @throws UnsupportedOperationException 实现方恒抛：本宿主不校验签名
     */
    Status verifyPath(Path path);

    /**
     * 某个条目的签名状态。
     *
     * @throws UnsupportedOperationException 实现方恒抛：本宿主不校验签名
     */
    Status getFileStatus(String path);

    /**
     * 清单里被信任的条目。
     *
     * @throws UnsupportedOperationException 实现方恒抛：本宿主不校验签名
     */
    Attributes getTrustedManifestEntries(String path);

    /**
     * 该 jar 是否带签名数据。
     *
     * @throws UnsupportedOperationException 实现方恒抛：本宿主不校验签名，没看过就没有答案
     */
    boolean hasSecurityData();

    /** 包名集合（上游 {@code javap -p -s}: {@code ()Ljava/util/Set;}）。 */
    Set<String> getPackages();

    /** 该 jar 提供的服务实现（{@code META-INF/services} 那一层）。 */
    List<Provider> getProviders();

    /** 模块名（上游：自动模块名或 {@code module-info} 里的名字）。 */
    String name();

    /** jar 内部路径；第一段 + 若干后续段。 */
    Path getPath(String first, String... more);

    /** 该 jar 在磁盘上的根路径（上游语义：jar 的 {@code Path} 本身，不是解压目录）。 */
    Path getRootPath();

    /**
     * 上游 {@code SecureJar.Status}：签名校验状态，四个取值按上游顺序抄
     * （{@code forgespi} 的 {@code IModFile#setSecurityStatus} 用这个类型，缺了它那个签名就声明不出来）。
     *
     * <p>本宿主不做签名校验，所以这个枚举只有取值、没有「谁在什么时候给文件定级」的语义；
     * 任何实现方要调用它，必须能说清依据，不许随手填 {@link #VERIFIED}。
     */
    enum Status {
        NONE,
        INVALID,
        UNVERIFIED,
        VERIFIED
    }

    /** 上游的服务提供者记录（{@code javap -p}: {@code record Provider(String serviceName, List<String> providers)}）。 */
    record Provider(String serviceName, List<String> providers) {
        public Provider {
            providers = List.copyOf(providers);
        }

        /**
         * 上游 {@code public static Provider fromPath(Path, BiPredicate)}（securejarhandler 2.1.10，access=9）：
         * 从一个 jar 里读出 {@code META-INF/services/<服务名>} 的实现清单。
         *
         * @throws UnsupportedOperationException 恒抛（{@code SHIM_MEMBER_UNIMPLEMENTED}）：
         *         上游那个 {@code BiPredicate} 的筛选对象（服务名与 jar 路径怎么配）只能从字节码看到两个 lambda，
         *         看不出它筛的是哪一侧；猜一个就是把「服务发现」写成另一件事——比不实现更糟
         */
        public static Provider fromPath(java.nio.file.Path path, java.util.function.BiPredicate filter) {
            throw new UnsupportedOperationException(
                    dev.unimute.failure.CapabilityGapCodes.Code.SHIM_MEMBER_UNIMPLEMENTED.code()
                            + ": 本宿主不提供 SecureJar.Provider 的读取，fromPath(Path, BiPredicate) 无处可答；"
                            + "上游 BiPredicate 的筛选语义无法从字节码确定，猜一个会把服务发现写成另一件事");
        }
    }

    /** 上游 {@code SecureJar.ModuleDataProvider}（7 个成员，顺序照抄）。 */
    interface ModuleDataProvider {

        /** 模块名。 */
        String name();

        /** 模块描述符（自动模块也会有：名字与包列表由 jar 内容推出）。 */
        ModuleDescriptor descriptor();

        /** 模块内容的定位 URI（上游对未命名模块返回 jar 的 {@code jar:file:…} URI）。 */
        URI uri();

        /** 在模块里找一个文件。 */
        Optional<URI> findFile(String path);

        /** 打开模块里的一个条目。 */
        Optional<InputStream> open(String path);

        /** 模块的清单；上游在没有清单时返回 {@code null}。 */
        Manifest getManifest();

        /**
         * 校验条目并返回签名者。
         *
         * @throws UnsupportedOperationException 实现方恒抛：本宿主不校验签名
         */
        CodeSigner[] verifyAndGetSigners(String name, byte[] bytes);
    }
}
