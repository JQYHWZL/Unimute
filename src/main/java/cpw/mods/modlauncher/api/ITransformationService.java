// 本文件由 tools/shim-gen 从上游字节生成后**手写补入**了本类剩余成员（生成器打不动的形态：
// record/嵌套记录、父类构造器要实参、嵌套枚举隐式成员、上游签名缺类型）。补入的成员各自在 javadoc 里
// 写明 upstream: 与「已实现 / 未实现」。重新生成会覆盖本文件——改动请同时改 tools/shim-gen 的输入。
package cpw.mods.modlauncher.api;

/**
 * <p>upstream: 上游坐标见下一行；本文件在生成后被手写补入成员，逐条见各成员 javadoc。
 * 上游 cpw.mods:modlauncher:10.0.9（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface ITransformationService {
    default java.util.Map.Entry additionalClassesLocator() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.api.ITransformationService#additionalClassesLocator()Ljava/util/Map$Entry;");
    }
    default java.util.Map.Entry additionalResourcesLocator() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.api.ITransformationService#additionalResourcesLocator()Ljava/util/Map$Entry;");
    }
    default void arguments(java.util.function.BiFunction a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.api.ITransformationService#arguments(Ljava/util/function/BiFunction;)V");
    }
    default java.util.List beginScanning(cpw.mods.modlauncher.api.IEnvironment a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.api.ITransformationService#beginScanning(Lcpw/mods/modlauncher/api/IEnvironment;)Ljava/util/List;");
    }
    default java.util.List completeScan(cpw.mods.modlauncher.api.IModuleLayerManager a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.api.ITransformationService#completeScan(Lcpw/mods/modlauncher/api/IModuleLayerManager;)Ljava/util/List;");
    }
    void initialize(cpw.mods.modlauncher.api.IEnvironment a0);
    java.lang.String name();
    void onLoad(cpw.mods.modlauncher.api.IEnvironment a0, java.util.Set a1);
    java.util.List transformers();

    /**
     * 上游抽象成员：把解析好的参数交给服务。
     *
     * <p>upstream: cpw.mods.modlauncher.api.ITransformationService#argumentValues(L…$OptionResult;)V
     */
    void argumentValues(ITransformationService.OptionResult a0);

    /**
     * 上游 {@code ITransformationService$Resource}：{@code (目标层, 资源 jar 列表)}。
     *
     * <p>upstream: cpw.mods.modlauncher.api.ITransformationService$Resource（record，访问器 {@code target()} / {@code resources()}）
     *
     * <p>已实现：全部（record 的分量、构造器与访问器由 javac 生成，与上游形态一致）。
     */
    record Resource(cpw.mods.modlauncher.api.IModuleLayerManager.Layer target,
            java.util.List<cpw.mods.jarhandling.SecureJar> resources) {
    }

    /**
     * 上游 {@code ITransformationService$OptionResult}。
     *
     * <p>upstream: cpw.mods.modlauncher.api.ITransformationService$OptionResult —— 两个抽象成员
     * {@code <V> V value(joptsimple.OptionSpec<V>)} 与 {@code <V> List<V> values(joptsimple.OptionSpec<V>)}。
     *
     * <p><b>未实现（且未声明）</b>：这两条成员的形参类型是 {@code joptsimple.OptionSpec}，而 {@code joptsimple}
     * 不在本仓的编译面（{@code libs/} 与依赖里都没有）。声明一个擦除后对不上的替身比缺成员更坏：模组按上游写的实现
     * 会在链接期对不上，而错误会指向模组。要补这两条，先由契约方决定是否引入 {@code joptsimple} 依赖。
     */
    interface OptionResult {
    }
}
