package cpw.mods.modlauncher;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.ILaunchHandlerService;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.INameMappingService;
import cpw.mods.modlauncher.api.TypesafeMap;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 上游 {@code modlauncher} 的 {@code Environment}（{@code javap -p} 原文：{@code implements IEnvironment}，
 * 成员 {@code getProperty}、{@code computePropertyIfAbsent}、{@code findLaunchPlugin}、{@code findLaunchHandler}、
 * {@code findModuleLayerManager}、{@code findNameMapping}）。
 *
 * <p>属性表是真的：{@link #getProperty}/{@link #computePropertyIfAbsent} 读写 {@link Launcher#blackboard()}
 * 那张 {@link TypesafeMap}，模组放进去的属性拿得回来。
 *
 * <p><b>五个 {@code find*} 都答空，而且都是事实而不是缺省值——但每一次答空都记一行缺口</b>
 * （{@code SHIM_MEMBER_UNIMPLEMENTED}，同一成员一次启动一行）：空 {@code Optional} 在上游既是
 * 「没有这个服务」也可能是「宿主没做这一块」，两者在调用方看来一样；不记行，这一块就永远不出现在
 * 启动摘要里。
 * {@code findLaunchPlugin} 答空是因为本宿主不装载 launch plugin（没有 modlauncher 的生命周期，一个也没有是真答案）；
 * {@code findLaunchHandler} 答空是因为启动入口固定是我们的（模组换不了它）；
 * {@code findModuleLayerManager} 答空是因为没有模块层（见 {@link IModuleLayerManager}）；
 * {@code findNameMapping} 答空是因为映射不走 modlauncher 的服务发现，走我们自己的投影链路。
 */
public final class Environment implements IEnvironment {

    private final TypesafeMap blackboard;

    Environment(TypesafeMap blackboard) {
        this.blackboard = blackboard;
    }

    public <T> Optional<T> getProperty(TypesafeMap.Key<T> key) {
        return blackboard.get(key);
    }

    public <T> T computePropertyIfAbsent(TypesafeMap.Key<T> key,
            Function<? super TypesafeMap.Key<T>, ? extends T> supplier) {
        return blackboard.computeIfAbsent(key, supplier);
    }

    /** 本宿主不装载 launch plugin：一个也没有是事实。 */
    public Optional<ILaunchPluginService> findLaunchPlugin(String name) {
        return absent("findLaunchPlugin", "modlauncher 的 launch plugin 生命周期（本宿主不装载插件）");
    }

    /** 启动入口固定是我们的，模组换不了它：没有可返回的处理器。 */
    public Optional<ILaunchHandlerService> findLaunchHandler(String name) {
        return absent("findLaunchHandler", "modlauncher 的启动处理器（入口固定是 dev.unimute.boot.UnimuteEntry）");
    }

    /** 本宿主没有模块层。 */
    public Optional<IModuleLayerManager> findModuleLayerManager() {
        return absent("findModuleLayerManager", "modlauncher 的四层模块体系（本宿主没有模块层）");
    }

    /**
     * 映射不在 modlauncher 的服务发现里：**唯一**的映射判据在我们的投影链路上
     * （{@code dev.unimute.preflight.host.HostNameMappings} / {@code dev.unimute.host.IntermediaryNames}）。
     *
     * <p>这里答空的意思是「modlauncher 这一路没有映射服务」，不是「我们没有映射」——
     * 两种说法对模组是同一件事（它拿不到 modlauncher 的形状），所以记一行缺口，别再让调用方猜。
     */
    public Optional<BiFunction<INameMappingService.Domain, String, String>> findNameMapping(String name) {
        return absent("findNameMapping", "modlauncher 形状的映射服务（映射在我们自己的投影链路上，不从这里出）");
    }

    /** 五个 {@code find*} 的共同结局：空 + 一行缺口。返回值类型由调用方的泛型定，语义只有一个。 */
    private static <T> Optional<T> absent(String member, String capability) {
        dev.unimute.host.RegistryBridge.shimCapabilityAbsent("modlauncher",
                "Environment#" + member, capability);
        return Optional.empty();
    }
}
