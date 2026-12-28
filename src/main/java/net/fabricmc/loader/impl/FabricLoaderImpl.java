package net.fabricmc.loader.impl;

import java.io.File;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.MappingResolver;
import net.fabricmc.loader.api.ObjectShare;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.impl.FabricLoaderImpl}：
 * 加载器自身的实现单例。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -constants}——六个公开静态常量
 * （{@code INSTANCE}、{@code ASM_VERSION=589824}、{@code VERSION="0.15.11"}、{@code MOD_ID="fabricloader"}、
 * {@code CACHE_DIR_NAME=".fabric"}、{@code REMAPPED_JARS_DIR_NAME="remappedJars"}）与公开方法面。
 *
 * <p>按「唯一主导原则」：加载器身份 / 环境 / 模组表只有一个来源——
 * {@link net.fabricmc.loader.api.FabricLoader#getInstance()}（宿主装配的那张表）。
 * 本类里凡是我们的 API 面答得了的，全部转发过去；答不了的（游戏提供者、access widener、
 * 进程级 {@code load()} 等）按既定口径带码拒绝（{@code SHIM_MEMBER_UNIMPLEMENTED}）。
 */
public final class FabricLoaderImpl extends net.fabricmc.loader.FabricLoader {

    public static final FabricLoaderImpl INSTANCE = new FabricLoaderImpl();

    public static final int ASM_VERSION = 589824;
    public static final String VERSION = "0.15.11";
    public static final String MOD_ID = "fabricloader";
    public static final String CACHE_DIR_NAME = ".fabric";
    public static final String REMAPPED_JARS_DIR_NAME = "remappedJars";

    private FabricLoaderImpl() {
        this.modMap = new java.util.HashMap();
    }

    private static net.fabricmc.loader.api.FabricLoader api() {
        return net.fabricmc.loader.api.FabricLoader.getInstance();
    }

    public void freeze() {
        throw unimplemented("freeze()", "加载器冻结态（不允许再注册模组的那个开关）");
    }

    public net.fabricmc.loader.impl.game.GameProvider getGameProvider() {
        throw unimplemented("getGameProvider()", "游戏提供者对象（上游的 GameProvider 面）");
    }

    public net.fabricmc.loader.impl.game.GameProvider tryGetGameProvider() {
        throw unimplemented("tryGetGameProvider()", "游戏提供者对象（上游的 GameProvider 面）");
    }

    public void setGameProvider(net.fabricmc.loader.impl.game.GameProvider provider) {
        throw unimplemented("setGameProvider(GameProvider)", "游戏提供者对象（上游的 GameProvider 面）");
    }

    public Object getGameInstance() {
        return api().getGameInstance();
    }

    @Override
    public String getRawGameVersion() {
        return api().getRawGameVersion();
    }

    @Override
    public EnvType getEnvironmentType() {
        return api().getEnvironmentType();
    }

    @Override
    public Path getGameDir() {
        return api().getGameDir();
    }

    @Override
    public File getGameDirectory() {
        return api().getGameDirectory();
    }

    @Override
    public Path getConfigDir() {
        return api().getConfigDir();
    }

    @Override
    public File getConfigDirectory() {
        return api().getConfigDirectory();
    }

    public void load() {
        throw unimplemented("load()", "上游加载器的启动流程（入口在 dev.unimute.boot，不在这里）");
    }

    public boolean hasEntrypoints(String key) {
        return !api().getEntrypoints(key, Object.class).isEmpty();
    }

    @Override
    public <T> List<T> getEntrypoints(String key, Class<T> type) {
        return api().getEntrypoints(key, type);
    }

    @Override
    public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
        return api().getEntrypointContainers(key, type);
    }

    @Override
    public <T> void invokeEntrypoints(String key, Class<T> type, Consumer<? super T> invoker) {
        api().invokeEntrypoints(key, type, invoker);
    }

    @Override
    public MappingResolver getMappingResolver() {
        return api().getMappingResolver();
    }

    @Override
    public ObjectShare getObjectShare() {
        return api().getObjectShare();
    }

    public net.fabricmc.loader.impl.discovery.ModCandidate getModCandidate(String id) {
        throw unimplemented("getModCandidate(String)", "上游的 ModCandidate 候选清单");
    }

    @Override
    public Optional<net.fabricmc.loader.api.ModContainer> getModContainer(String modId) {
        return api().getModContainer(modId);
    }

    @Override
    public Collection<net.fabricmc.loader.api.ModContainer> getAllMods() {
        return api().getAllMods();
    }

    public List<net.fabricmc.loader.impl.ModContainerImpl> getModsInternal() {
        throw unimplemented("getModsInternal()", "上游的 ModContainerImpl 内部容器类型");
    }

    @Override
    public boolean isModLoaded(String modId) {
        return api().isModLoaded(modId);
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return api().isDevelopmentEnvironment();
    }

    public void loadAccessWideners() {
        throw unimplemented("loadAccessWideners()", "上游的 access widener 加载流程");
    }

    public void prepareModInit(Path newRunDir, Object gameInstance) {
        throw unimplemented("prepareModInit(Path, Object)", "上游的模组初始化前准备流程");
    }

    public net.fabricmc.loader.impl.lib.accesswidener.AccessWidener getAccessWidener() {
        throw unimplemented("getAccessWidener()", "上游的 AccessWidener 对象");
    }

    public void setGameInstance(Object gameInstance) {
        throw unimplemented("setGameInstance(Object)", "上游的游戏实例登记");
    }

    @Override
    public String[] getLaunchArguments(boolean sanitize) {
        return api().getLaunchArguments(sanitize);
    }

    @Override
    protected Path getModsDirectory0() {
        return api().getGameDir().resolve("mods");
    }

    private static UnsupportedOperationException unimplemented(String member, String capability) {
        dev.unimute.host.RegistryBridge.shimMemberUnimplemented("fabric-loader",
                "FabricLoaderImpl#" + member, capability);
        return new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " FabricLoaderImpl#" + member + " 需要" + capability + "，宿主没有这一块；"
                        + "加载器身份 / 环境 / 模组表请走 net.fabricmc.loader.api.FabricLoader#getInstance()。");
    }
    // region generated by tools/shim-gen from net.fabricmc:fabric-loader:0.15.11 sha256=f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08；不要手改，改请改生成器
    protected final java.util.Map modMap;
    protected java.util.List mods;
    public static class InitHelper {
        public static net.fabricmc.loader.impl.FabricLoaderImpl get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.FabricLoaderImpl.InitHelper#get()Lnet/fabricmc/loader/impl/FabricLoaderImpl;");
        }
        public InitHelper() {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.FabricLoaderImpl.InitHelper#<init>()V");
        }
    }
    // endregion generated by tools/shim-gen
        public void dumpNonFabricMods(java.util.List a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.FabricLoaderImpl#dumpNonFabricMods(Ljava/util/List;)V");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.api.ClassTweaker getClassTweaker() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.FabricLoaderImpl#getClassTweaker()Lnet/fabricmc/loader/impl/lib/classtweaker/api/ClassTweaker;");
        }
        public net.fabricmc.loader.impl.metadata.DependencyOverrides getDependencyOverrides() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.FabricLoaderImpl#getDependencyOverrides()Lnet/fabricmc/loader/impl/metadata/DependencyOverrides;");
        }
        public void loadClassTweakers() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.FabricLoaderImpl#loadClassTweakers()V");
        }
}
