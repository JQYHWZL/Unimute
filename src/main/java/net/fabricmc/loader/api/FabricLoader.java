package net.fabricmc.loader.api;

import java.io.File;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

/**
 * 上游 {@code fabric-loader 0.20.1} 的 {@code FabricLoader} 面，由我们作答（唯一主导原则）。
 *
 * <p>答案的唯一来源是 {@code dev.unimute.host.FabricModIndex}——宿主加载时装配的那张模组表。
 * 垫片不自己攒一份：两份表一旦不一致，模组会按假数据分支，而日志里什么都不显示。
 *
 * <p>实现情况（逐条）：
 * <ul>
 *   <li>{@link #isModLoaded(String)}、{@link #getModContainer(String)}、{@link #getAllMods()}：答，来源同上；
 *       <b>表还没装配时一律抛 {@link IllegalStateException}</b>——「我们还没准备好」与「模组真的不在」
 *       是两个答案，折成一个 {@code false} 会让模组走错分支，而日志里什么都没有（本项目点名的形态）；</li>
 *   <li>{@link #getGameDir()}、{@link #getConfigDir()} 及其 {@code *Directory()} 形：答，取自宿主记录的启动目录；</li>
 *   <li>{@link #isDevelopmentEnvironment()}：恒 {@code false}（我们从发行制品装载）；</li>
 *   <li>{@link #getEnvironmentType()}：答客户端（本宿主目前只有客户端路径）；</li>
 *   <li>{@link #getEntrypoints(String, Class)} 一族：抛 {@link UnsupportedOperationException}——
 *       入口点由宿主的台账驱动，从这里再取一遍会让模组初始化跑第二遍；</li>
 *   <li>{@link #getObjectShare()}：答，内存表；</li>
 *   <li>{@link #getRawGameVersion()}：答，取自契约表 {@code contracts/version-identity.json}
 *       （{@code LoaderIdentity}）——版本数字只能有一处来源；</li>
 *   <li>{@link #getMappingResolver()}、{@link #getLaunchArguments(boolean)}、{@link #getGameInstance()}：
 *       抛——我们还没有承载这些东西的答案。</li>
 * </ul>
 */
public interface FabricLoader {

    static FabricLoader getInstance() {
        return Instance.INSTANCE;
    }

    <T> List<T> getEntrypoints(String key, Class<T> type);

    <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type);

    <T> void invokeEntrypoints(String key, Class<T> type, Consumer<? super T> invoker);

    ObjectShare getObjectShare();

    MappingResolver getMappingResolver();

    Optional<ModContainer> getModContainer(String modId);

    Collection<ModContainer> getAllMods();

    boolean isModLoaded(String modId);

    boolean isDevelopmentEnvironment();

    EnvType getEnvironmentType();

    String getRawGameVersion();

    Object getGameInstance();

    Path getGameDir();

    File getGameDirectory();

    Path getConfigDir();

    File getConfigDirectory();

    String[] getLaunchArguments(boolean sanitize);

    /** 单例与数据落点：宿主的模组表 + 启动目录。 */
    final class Instance implements FabricLoader {

        private static final FabricLoader INSTANCE = new Instance();

        private static final ObjectShare SHARED = dev.unimute.host.FabricModIndex.objectShare();

        private Instance() {
        }

        @Override
        public <T> List<T> getEntrypoints(String key, Class<T> type) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "入口点由宿主的登记簿驱动，不从加载器 API 再取一遍（key=" + key + "）");
        }

        @Override
        public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "入口点由宿主的登记簿驱动，不从加载器 API 再取一遍（key=" + key + "）");
        }

        @Override
        public <T> void invokeEntrypoints(String key, Class<T> type, Consumer<? super T> invoker) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "入口点由宿主的登记簿驱动，不从加载器 API 再触发一遍（key=" + key + "）");
        }

        @Override
        public ObjectShare getObjectShare() {
            return SHARED;
        }

        @Override
        public MappingResolver getMappingResolver() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "映射解析器还没有接到运行时（我们用自己的映射表，不对外答）");
        }

        @Override
        public Optional<ModContainer> getModContainer(String modId) {
            requireModTable();
            return dev.unimute.host.FabricModIndex.container(modId);
        }

        @Override
        public Collection<ModContainer> getAllMods() {
            return dev.unimute.host.FabricModIndex.containers()
                    .orElseThrow(() -> new IllegalStateException(
                            "宿主还没有装配模组表：FabricLoader 在加载期绑定之前被调用了"));
        }

        @Override
        public boolean isModLoaded(String modId) {
            requireModTable();
            return dev.unimute.host.FabricModIndex.container(modId).isPresent();
        }

        /**
         * 「表还没装配」不等于「没有这个模组」。
         *
         * <p>此前 {@code isModLoaded} 直接问 {@code FabricModIndex.container}，表没装配时它返回空，
         * 于是我们答 {@code false}——模组在装配前问「装没装 X」会走错分支，而日志里一行都没有。
         * 同类的 {@code getAllMods} 一直是抛的，两条查询不该有两种政策。
         */
        private static void requireModTable() {
            if (dev.unimute.host.FabricModIndex.containers().isEmpty()) {
                throw new IllegalStateException(
                        "宿主还没有装配模组表：FabricLoader 的模组查询在加载期绑定之前被调用了");
            }
        }

        @Override
        public boolean isDevelopmentEnvironment() {
            return false;
        }

        @Override
        public EnvType getEnvironmentType() {
            return EnvType.CLIENT;
        }

        /**
         * 原版版本号：读契约表 {@code contracts/version-identity.json} 的 {@code minecraft} 一条
         * （{@code LoaderIdentity}），不在这里写常量。
         *
         * <p>为什么这次是「答」而不是抛：以前抛 UOE 的理由是「没有答案的来源」，现在契约表就是来源。
         * 表读不到时 {@code LoaderIdentity} 会抛 {@code VERSION_IDENTITY_ABSENT} 并点名找过哪些位置——
         * 那是**我们缺契约文件**，不是这个 API 没实现，两种结局的码不同、归属也不同。
         */
        @Override
        public String getRawGameVersion() {
            return dev.unimute.host.LoaderIdentity.minecraft();
        }

        @Override
        public Object getGameInstance() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "游戏实例还没有接到加载器 API");
        }

        @Override
        public Path getGameDir() {
            return dev.unimute.host.FabricModIndex.gameDir();
        }

        @Override
        public File getGameDirectory() {
            return getGameDir().toFile();
        }

        @Override
        public Path getConfigDir() {
            return getGameDir().resolve("config");
        }

        @Override
        public File getConfigDirectory() {
            return getConfigDir().toFile();
        }

        @Override
        public String[] getLaunchArguments(boolean sanitize) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "启动参数还不对外答（sanitize=" + sanitize + "）");
        }
    }
}
