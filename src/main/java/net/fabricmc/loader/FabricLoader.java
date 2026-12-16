package net.fabricmc.loader;

import java.io.File;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.MappingResolver;
import net.fabricmc.loader.api.ObjectShare;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.FabricLoader}（<b>根包</b>旧 API，
 * 上游标了 {@code @Deprecated}「用 {@code net.fabricmc.loader.api.FabricLoader} 代替」）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/FabricLoader.java（根包旧 API）
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照 + {@code javap -p} 成员表：
 * 抽象类，实现 {@link net.fabricmc.loader.api.FabricLoader}；成员为静态常量 {@link #INSTANCE}、
 * {@link #getModsDirectory()}、{@link #getEntrypoints(String, Class)}（abstract）、
 * {@link #getModContainers()}、{@link #getMods()}、{@link #getModsDirectory0()}（protected abstract）。
 *
 * <p>为什么它必须存在：上游把「取模组列表 / 取模组目录」的<b>旧入口</b>放在根包，旧模组按这个包名链接；
 * 少了它，那些模组在链接期就 {@code NoClassDefFoundError}，而报错会指向模组自己。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #INSTANCE}：<b>实现</b>。上游是 {@code FabricLoaderImpl.InitHelper.get()}（引导真正的实现单例）；
 *       我们这里是一个把全部调用<b>转发给</b> {@link net.fabricmc.loader.api.FabricLoader#getInstance()} 的
 *       私有实现。这样「加载器身份/环境/模组表」仍然只有一个来源，旧入口不会变成第二个真相。</li>
 *   <li>{@link #getModsDirectory()}：<b>实现</b>，上游原文是 {@code getModsDirectory0().toFile()}。</li>
 *   <li>{@link #getEntrypoints(String, Class)}：<b>只有声明</b>（上游 abstract），转发见下面的实现类；
 *       而 {@code api.FabricLoader#getEntrypoints} 在我们这里本来就抛（入口点由宿主登记簿驱动，
 *       不从加载器 API 再取一遍），所以这条链的最终结局是带码的 {@code UnsupportedOperationException}，
 *       而不是一个空表。</li>
 *   <li>{@link #getMods()}、{@link #getModContainers()}：<b>抛</b>，带 {@code SHIM_MEMBER_UNIMPLEMENTED}。
 *       上游这两条是「把 api 容器强转成根包容器」；我们没有任何 {@code net.fabricmc.loader.ModContainer}
 *       的实例（宿主只有 api 那一套），强转会抛 {@code ClassCastException}——那既没有码也指不出原因。
 *       <b>不返回空表</b>：空表会被模组读成「一个模组都没装」。</li>
 *   <li>{@link #getModsDirectory0()}：<b>实现</b>，取 {@code api.FabricLoader#getGameDir()} 下的 {@code mods}
 *       （Fabric 的约定目录）。<b>注意</b>：宿主若将来有单独的 mods 目录配置项，这里要改成取那一处，
 *       不许两处各算一遍。</li>
 * </ul>
 */
@Deprecated
public abstract class FabricLoader implements net.fabricmc.loader.api.FabricLoader {

    /**
     * 上游同名常量（{@code FabricLoaderImpl.InitHelper.get()}）。
     *
     * @deprecated 上游原话：「尽量用 {@code api.FabricLoader#getInstance()}，缺什么报 issue」。
     */
    @Deprecated
    public static final FabricLoader INSTANCE = new Delegating();

    public File getModsDirectory() {
        return getModsDirectory0().toFile();
    }

    @Override
    public abstract <T> List<T> getEntrypoints(String key, Class<T> type);

    public Collection<ModContainer> getModContainers() {
        throw unimplemented("getModContainers()", "根包旧容器实例（net.fabricmc.loader.ModContainer）");
    }

    public List<ModContainer> getMods() {
        throw unimplemented("getMods()", "根包旧容器实例（net.fabricmc.loader.ModContainer）");
    }

    protected abstract Path getModsDirectory0();

    private static UnsupportedOperationException unimplemented(String member, String capability) {
        dev.unimute.host.RegistryBridge.shimMemberUnimplemented("fabric-loader", "FabricLoader#" + member, capability);
        return new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " net/fabricmc/loader/FabricLoader#" + member + " 需要" + capability + "，宿主没有："
                        + "我们的模组表是 api 那一套（net.fabricmc.loader.api.ModContainer），没有根包旧容器的实例；"
                        + "强转会在取元素时抛 ClassCastException（既无码也指不出原因），返回空表又会被读成「一个模组都没装」。"
                        + "要旧容器请联系我们用 api 入口（getAllMods()）。");
    }

    /** 把根包旧入口的每一次调用转发给唯一真相 {@code api.FabricLoader#getInstance()}。 */
    private static final class Delegating extends FabricLoader {

        @Override
        public <T> List<T> getEntrypoints(String key, Class<T> type) {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypoints(key, type);
        }

        @Override
        public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypointContainers(key, type);
        }

        @Override
        public <T> void invokeEntrypoints(String key, Class<T> type, java.util.function.Consumer<? super T> invoker) {
            net.fabricmc.loader.api.FabricLoader.getInstance().invokeEntrypoints(key, type, invoker);
        }

        @Override
        public ObjectShare getObjectShare() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
        }

        @Override
        public MappingResolver getMappingResolver() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getMappingResolver();
        }

        @Override
        public java.util.Optional<net.fabricmc.loader.api.ModContainer> getModContainer(String modId) {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(modId);
        }

        @Override
        public Collection<net.fabricmc.loader.api.ModContainer> getAllMods() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods();
        }

        @Override
        public boolean isModLoaded(String modId) {
            return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(modId);
        }

        @Override
        public boolean isDevelopmentEnvironment() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment();
        }

        @Override
        public EnvType getEnvironmentType() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType();
        }

        @Override
        public String getRawGameVersion() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getRawGameVersion();
        }

        @Override
        public Object getGameInstance() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
        }

        @Override
        public Path getGameDir() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir();
        }

        @Override
        public File getGameDirectory() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDirectory();
        }

        @Override
        public Path getConfigDir() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
        }

        @Override
        public File getConfigDirectory() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDirectory();
        }

        @Override
        public String[] getLaunchArguments(boolean sanitize) {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getLaunchArguments(sanitize);
        }

        @Override
        protected Path getModsDirectory0() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("mods");
        }
    }
}
