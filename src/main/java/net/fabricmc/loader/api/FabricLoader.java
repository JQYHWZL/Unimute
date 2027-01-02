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
 *   <li>{@link #getGameDir()}、{@link #getConfigDir()} 及其 {@code *Directory()} 形：答，取自宿主记录的启动目录；
 *       {@link #getConfigDir()} 另按上游形态惰性创建该目录（上游 {@code FabricLoaderImpl#getConfigDir} 同一语义）；</li>
 *   <li>{@link #isDevelopmentEnvironment()}：恒 {@code false}（我们从发行制品装载）；</li>
 *   <li>{@link #getEnvironmentType()}：答客户端（本宿主目前只有客户端路径）；</li>
 *   <li>{@link #getEntrypoints(String, Class)} 一族：<b>答</b>，来源是宿主的入口点登记簿
 *       （{@code PendingEntrypoints}）；对象与我们执行的是同一个（{@code EntrypointInvoker} 按模组+类缓存），
 *       所以模组按 {@code ==} 判同一性也是对的。2026-12-20 之前这三个方法抛 UOE——真实模组一调即崩；</li>
 *   <li>{@link #getObjectShare()}：答，内存表；</li>
 *   <li>{@link #getRawGameVersion()}：答，取自契约表 {@code contracts/version-identity.json}
 *       （{@code LoaderIdentity}）——版本数字只能有一处来源；</li>
 *   <li>{@link #getMappingResolver()}：<b>答</b>，运行期命名空间按宿主实际投影目标如实回答
 *       （{@code intermediary} / 26.x 的 {@code mojmap}），各命名空间的名字来自宿主本次装配的映射表
 *       （见 {@code dev.unimute.host.HostMappingResolver}）；未承载的只剩
 *       {@link #getLaunchArguments(boolean)}、{@link #getGameInstance()}：抛——我们还没有它们的数据来源。</li>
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

        /**
         * 这个键下所有已登记的入口点对象，顺序即我们执行的顺序。
         *
         * <p>2026-12-20 之前这里抛 {@code UnsupportedOperationException}——而真实模组（模组菜单一类的集成、
         * 附属模组发现主模组的入口点）会在自己的 {@code onInitialize} 里调它，**一调即崩**。
         * 数据本来就在宿主的登记簿里（{@link dev.unimute.host.PendingEntrypoints}），照上游形态给出去即可。
         *
         * <p>只返回 {@code type} 的实例：登记项声明的接口与调用方要的类型对不上，是那个模组自己声明错了，
         * 我们不替它转，也不把别人的对象塞进这个表。
         */
        @Override
        public <T> List<T> getEntrypoints(String key, Class<T> type) {
            List<T> result = new java.util.ArrayList<>();
            for (dev.unimute.host.PendingEntrypoints.EntrypointRecord record : recordsOf(key)) {
                if (type.isInstance(record.instance())) {
                    result.add(type.cast(record.instance()));
                }
            }
            return List.copyOf(result);
        }

        /** 同上，但每条带上「谁提供的」——模组菜单一类要在列表里显示模组名。 */
        @Override
        public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
            List<EntrypointContainer<T>> result = new java.util.ArrayList<>();
            for (dev.unimute.host.PendingEntrypoints.EntrypointRecord record : recordsOf(key)) {
                if (!type.isInstance(record.instance())) {
                    continue;
                }
                ModContainer provider = dev.unimute.host.FabricModIndex.container(record.modId())
                        .orElseThrow(() -> new IllegalStateException(
                                "入口点登记项属于模组 " + record.modId() + "，而模组表里没有它："
                                        + "两张表的来源必须是同一次装配（key=" + key + "）"));
                result.add(new Container<>(type.cast(record.instance()), provider, record.modId()));
            }
            return List.copyOf(result);
        }

        /**
         * 照上游语义把每一条入口点调一遍：调用方给的动作对每个实例各跑一次，顺序同 {@link #getEntrypoints}。
         *
         * <p>与「我们自己跑一遍入口点」不冲突：这里调的是调用方（模组）指定的动作，不是宿主的执行台账；
         * 台账只记宿主自己触发的那些，两边不重复计数。
         */
        @Override
        public <T> void invokeEntrypoints(String key, Class<T> type, Consumer<? super T> invoker) {
            java.util.Objects.requireNonNull(invoker, "invoker");
            for (T entrypoint : getEntrypoints(key, type)) {
                invoker.accept(entrypoint);
            }
        }

        private static List<dev.unimute.host.PendingEntrypoints.EntrypointRecord> recordsOf(String key) {
            java.util.Objects.requireNonNull(key, "key");
            return dev.unimute.host.PendingEntrypoints.entrypointsSnapshot(key);
        }

        /**
         * 一条入口点容器：上游的 {@code ModContainerEntrypointContainer} 就是「实例 + 提供者 + 定义串」。
         *
         * <p>{@code getDefinition()} 上游给的是 {@code modid:class/instance} 一类可读串，这里按同一形态拼，
         * 因为模组菜单会把它原样显示给玩家——留一句 UOE 等于在玩家界面上崩。
         */
        private record Container<T>(T entrypoint, ModContainer provider, String modId)
                implements EntrypointContainer<T> {

            @Override
            public T getEntrypoint() {
                return entrypoint;
            }

            @Override
            public ModContainer getProvider() {
                return provider;
            }

            @Override
            public String getDefinition() {
                return modId + ":" + entrypoint.getClass().getName() + "/instance";
            }
        }

        @Override
        public ObjectShare getObjectShare() {
            return SHARED;
        }

        /**
         * 上游 {@code MappingResolver} 的真实现（{@code dev.unimute.host.HostMappingResolver}）。
         *
         * <p>此前这里抛 {@code UnsupportedOperationException}——而 fabric-api 的 cardinal-components 在静态
         * 初始化里就调 {@code FabricLoader.getInstance().getMappingResolver().mapClassName("intermediary", …)}
         * （Botania ← Trinkets ← CCA 的入口点链路），一调即崩。现在答案来自宿主自己的映射表：
         * 运行期命名空间内恒等，其余命名空间按本次装配的表回答，未知名字/命名空间原样返回（上游语义）。
         */
        @Override
        public MappingResolver getMappingResolver() {
            return dev.unimute.host.HostMappingResolver.shared();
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
            java.util.Optional<Boolean> identity = identityAnswer(modId);
            return identity.orElseGet(
                    () -> dev.unimute.host.FabricModIndex.container(modId).isPresent());
        }

        /**
         * 平台身份三问：{@code minecraft} 恒在；{@code forge}/{@code fabricloader}/{@code fabric} 按**提问模组自己的
         * 来源格式**作答（模组按来源格式分支，答错会让它走错路：Forge 料答 fabricloader 等于告诉它「这个平台不是
         * 我以为的那个」）。{@code neoforge} 在 1.20.1 上恒 false（见 {@code ForgeLineIdentity}）。
         *
         * <p>此前这里直接查模组表，三问全 false——模组的 {@code isLoaded("forge")} 分支因此走错，日志里一行都没有。
         * 没有当前模组上下文（原版/宿主自己问）时，答「这一批里有没有这种来源格式的模组」。
         */
        private static java.util.Optional<Boolean> identityAnswer(String modId) {
            if ("minecraft".equals(modId)) {
                return java.util.Optional.of(true);
            }
            if ("neoforge".equals(modId)) {
                return java.util.Optional.of(false);
            }
            if (!"forge".equals(modId) && !"fabricloader".equals(modId) && !"fabric".equals(modId)) {
                return java.util.Optional.empty();
            }
            String wanted = "forge".equals(modId) ? "FORGE" : "FABRIC";
            String caller = dev.unimute.host.HostBridge.currentMod();
            if (caller != null) {
                return java.util.Optional.of(dev.unimute.host.FabricModIndex.sourceFormat(caller)
                        .map(wanted::equals).orElse(false));
            }
            return java.util.Optional.of(dev.unimute.host.FabricModIndex.sourceFormats().values().stream()
                    .anyMatch(wanted::equals));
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

        /**
         * 配置目录：{@code <游戏目录>/config}，**不存在时按上游语义惰性创建**。
         *
         * <p>上游 fabric-loader（{@code FabricLoaderImpl#getConfigDir}）就是「先建再还」：
         * {@code Files.createDirectories(configDir)}，建失败抛 {@code RuntimeException("Creating config directory", e)}。
         * 此前这里只 {@code resolve("config")} 不建目录——moonlight 的 {@code FabricConfigSpec} 在首次加载时
         * {@code new FileOutputStream(config/moonlight-common.json)} 因父目录不存在抛 {@code FileNotFoundException}，
         * 它 {@code catch} 后照常走 {@code onRefresh()}，而 {@code ConfigValue.value} 只有
         * {@code saveToJson}（在写文件那一趟）才会用默认值补上——于是 {@code Supplier.get()} 答 {@code null}，
         * moonlight（{@code globalPacksDir.isEmpty()}）与 supplementaries（{@code xp.isEmpty()}）双双 NPE。
         * 事故现场（CI run 53168433446）：日志两行 {@code Failed to save config literal{Common Configs}: FileNotFoundException .../config/moonlight-common.json}。
         */
        @Override
        public Path getConfigDir() {
            Path configDir = getGameDir().resolve("config");
            if (!java.nio.file.Files.exists(configDir)) {
                try {
                    java.nio.file.Files.createDirectories(configDir);
                } catch (java.io.IOException e) {
                    throw new RuntimeException("Creating config directory", e);
                }
            }
            return configDir;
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
