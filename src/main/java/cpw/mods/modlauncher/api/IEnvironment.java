package cpw.mods.modlauncher.api;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 上游 {@code modlauncher} 10.0.9 的 {@code cpw.mods.modlauncher.api.IEnvironment}：
 * launcher 运行环境对外暴露的属性读写与服务发现入口。
 *
 * <h2>为什么必须声明这个接口</h2>
 *
 * <p>{@code cpw.mods.modlauncher.Environment} 上游是 {@code implements IEnvironment}。模组把
 * {@code env} 当 {@code IEnvironment} 判型、强转、或把一个 {@code Environment} 交给要
 * {@code IEnvironment} 参数的方法（例如 {@code FMLPaths.setup(IEnvironment)}）时，判的是这个接口在不在
 * 类的 {@code interfaces} 表里——成员面比不出这一维，缺了会在链接期落空。
 *
 * <h2>成员面（{@code javap -p} 原文，modlauncher 10.0.9，六个抽象 + 一个静态）</h2>
 *
 * <pre>
 * public interface IEnvironment {
 *   &lt;T&gt; Optional&lt;T&gt; getProperty(TypesafeMap.Key&lt;T&gt;);
 *   &lt;T&gt; T computePropertyIfAbsent(TypesafeMap.Key&lt;T&gt;, Function&lt;? super TypesafeMap.Key&lt;T&gt;, ? extends T&gt;);
 *   Optional&lt;ILaunchPluginService&gt; findLaunchPlugin(String);
 *   Optional&lt;ILaunchHandlerService&gt; findLaunchHandler(String);
 *   Optional&lt;IModuleLayerManager&gt; findModuleLayerManager();
 *   Optional&lt;BiFunction&lt;INameMappingService.Domain, String, String&gt;&gt; findNameMapping(String);
 *   static &lt;T&gt; Supplier&lt;TypesafeMap.Key&lt;T&gt;&gt; buildKey(String, Class&lt;? super T&gt;);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：六个抽象成员由 {@link cpw.mods.modlauncher.Environment} 提供。{@code buildKey} 的
 * 工厂实现需要的 {@code TypesafeMap.Key} 构造在本宿主里是受限的，这里带码抛而不是伪造一个键。
 */
public interface IEnvironment {

    /** 读一个属性；不存在时返回 {@code Optional.empty()}（上游语义）。 */
    <T> Optional<T> getProperty(TypesafeMap.Key<T> key);

    /** 属性不存在时用 supplier 算一个再写回；返回值是写回后的那个。 */
    <T> T computePropertyIfAbsent(TypesafeMap.Key<T> key,
            Function<? super TypesafeMap.Key<T>, ? extends T> supplier);

    /** 按名字找一个 launch plugin。 */
    Optional<ILaunchPluginService> findLaunchPlugin(String name);

    /** 按名字找一个 launch handler。 */
    Optional<ILaunchHandlerService> findLaunchHandler(String name);

    /** 找一个模块层管理器。 */
    Optional<IModuleLayerManager> findModuleLayerManager();

    /** 按名字找一套名称映射：{@code (domain, name) -> mapped}。 */
    Optional<BiFunction<INameMappingService.Domain, String, String>> findNameMapping(String name);

    /**
     * 造一个 {@code TypesafeMap.Key} 的 supplier。
     *
     * <p>带码抛：本宿主的 {@link TypesafeMap.Key} 构造是私有的，没有对外的「按名字造键」工厂。
     * 返回一个造不出来的键，比让调用方拿到 {@code null} 更糟——那会在真正用到键的地方才炸，且看不出归属。
     */
    static <T> Supplier<TypesafeMap.Key<T>> buildKey(String name, Class<? super T> type) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IEnvironment.buildKey 需要按 (name, type) 造 TypesafeMap.Key，本宿主的 Key 构造受限，暂不提供该工厂");
    }

    /**
     * 上游 {@code IEnvironment$Keys}：环境里那几把标准键的持有类。
     *
     * <p>upstream: cpw.mods.modlauncher.api.IEnvironment$Keys（modlauncher 10.0.9）——公开类，公开面只有隐式构造器；
     * 各键常量是包内可见字段，不进公开面。
     *
     * <p>已实现：无（上游公开面为空）。
     * 未实现：无——本类只是让 {@code Keys} 这个类型名可解析（模组偶尔直接 {@code new Keys()} 拿键）。
     */
    final class Keys {
    }
}
