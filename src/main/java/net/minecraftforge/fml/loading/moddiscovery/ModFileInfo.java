package net.minecraftforge.fml.loading.moddiscovery;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraftforge.forgespi.language.IConfigurable;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;

/**
 * 一个模组文件的信息（对标 Forge 1.20.1-47.4.28 的
 * {@code net.minecraftforge.fml.loading.moddiscovery.ModFileInfo}）。
 *
 * <p>上游 javap 原文：{@code public class ModFileInfo implements IModFileInfo, IConfigurable}，
 * 成员含 {@code getMods()}、{@code getFile()}、{@code getLicense()}、{@code showAsResourcePack()} 等。
 *
 * <p><b>为什么这个类型非存在不可</b>：{@code LoadingModList#getModFileById} 的**返回类型**就是它。
 * 模组只做 {@code if (getModFileById("x") != null)} 这种判断（flywheel 的 {@code isModLoaded} 就是这一句），
 * 所以类型缺席不是「少一个便利方法」，而是那条 {@code invokevirtual} 在解析返回类型时就
 * {@code NoClassDefFoundError}。
 *
 * <p><b>答得出什么</b>：{@link #getMods()}（这个文件里声明的模组）、{@link #getFile()}（真实制品视图）、
 * {@link #versionString()}（第一个模组的版本串）。其余上游成员读的是 {@code mods.toml} 原始树
 * （{@code getLicense}/{@code getConfigElement}/{@code getIssueURL}），转换期作为展示性键丢弃了，
 * 运行期没有真值 —— 它们按具名缺口登记，不在这里声明。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ModFileInfo implements IModFileInfo {

    private final List<IModInfo> mods;
    private final ModFile file;

    /** 只由 {@link ModFile} 构造：文件视图与模组表必须是同一份，否则两者会各说一套。 */
    ModFileInfo(List<IModInfo> mods, ModFile file) {
        this.mods = List.copyOf(mods);
        this.file = java.util.Objects.requireNonNull(file, "file");
    }

    @Override
    public List<IModInfo> getMods() {
        return mods;
    }

    /** 这个文件本身（与 {@link ModFile#getModFileInfo()} 指向同一个对象）。 */
    @Override
    public ModFile getFile() {
        return file;
    }

    /**
     * 第一个模组的版本串。
     *
     * <p><b>上游字节码原样</b>：{@code getMods().get(0).getVersion().toString()}——不是缓存字段，
     * 也不是 Forge 版本号。空列表在上游同样会抛 {@code IndexOutOfBoundsException}（模组文件至少声明一个模组，
     * 空的那个在装载阶段就被拒了），这里不额外加守卫：加一个「空就返回空串」会让上游不可能出现的情形
     * 在我们这里静默成功，模组拿到空版本串后按它比较，谁也查不出为什么。
     */
    @Override
    public String versionString() {
        return mods.get(0).getVersion().toString();
    }

    /**
     * 上游标记「这个模组文件仅客户端可用」的属性键，模组拿它读 {@code mods.toml} 的布尔标记。
     */
    public static final String CLIENT_SIDE_ONLY_PROP = "CLIENT_SIDE_ONLY";

    /** 制品根目录下那份 {@code mods.toml} 的原始树（按需读一次，键路径与上游同一个口径）。 */
    private IConfigurable fileConfig;

    /**
     * 上游 {@code getConfigElement}：从 {@code mods.toml} 原始树按路径取值。
     *
     * <p>现阶段按**原文件**读（转换期丢弃的只是转换产物里的树，不是制品里的那一份）：真机读它的是
     * BadOptimizations 的 {@code ForgePlatformMethods#getModIncompatibilities}——它拿这个去问别的模组
     * 「你有没有声明和我的不兼容」。之前这里恒抛 {@code UnsupportedOperationException}，于是那件模组
     * 在 {@code Config.<clinit>} 里以 {@code ExceptionInInitializerError} 炸掉（错算在模组头上）。
     *
     * <p>没有 {@code mods.toml} 的制品（{@code minecraft} / {@code forge} 伪模组）答空树——
     * 那本来就是「这份文件没有配置项」，不是编造。
     */
    public <T> Optional<T> getConfigElement(String... key) {
        @SuppressWarnings("unchecked")
        Optional<T> value = (Optional<T>) fileConfig().getConfigElement(key);
        return value;
    }

    private IConfigurable fileConfig() {
        synchronized (this) {
            if (fileConfig == null) {
                fileConfig = readFileConfig();
            }
            return fileConfig;
        }
    }

    private IConfigurable readFileConfig() {
        java.nio.file.Path jar = file.getFilePath();
        if (jar == null || !java.nio.file.Files.isRegularFile(jar)) {
            return new NightConfigWrapper(com.electronwill.nightconfig.core.Config.inMemory());
        }
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            java.util.zip.ZipEntry entry = zip.getEntry("META-INF/mods.toml");
            if (entry == null) {
                entry = zip.getEntry("META-INF/neoforge.mods.toml");
            }
            if (entry == null) {
                return new NightConfigWrapper(com.electronwill.nightconfig.core.Config.inMemory());
            }
            try (java.io.Reader reader = new java.io.InputStreamReader(zip.getInputStream(entry),
                    java.nio.charset.StandardCharsets.UTF_8)) {
                return new NightConfigWrapper(
                        new com.electronwill.nightconfig.toml.TomlParser().parse(reader));
            }
        } catch (java.io.IOException unreadable) {
            throw new java.io.UncheckedIOException("读不出制品的 mods.toml：" + jar, unreadable);
        }
    }

    /**
     * 上游 {@code getIssueURL}：{@code mods.toml} 的 {@code issueTrackerURL}。
     * 原始树在转换期被丢弃，运行期没有真值可答，按既定口径带码拒绝。
     */
    public java.net.URL getIssueURL() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ModFileInfo#getIssueURL：mods.toml 的 issueTrackerURL 在转换期被丢弃，运行期没有真值可答");
    }

    /**
     * 上游的主构造器：接收文件、配置树与配置回调。
     *
     * <p>配置树与回调在转换期被丢弃，无法安全转调；给出静默实现会让模组按「配置已加载」的前提继续跑。
     */
    public ModFileInfo(ModFile file, IConfigurable config, Consumer<Object> configHandler, List<IModInfo> modList) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#<init>(ModFile,IConfigurable,Consumer,List)：该构造器的配置树与回调在转换期被丢弃，安全转调会静默丢掉配置，模组按配置存在的前提继续跑就是静默少功能");
    }

    /** 返回第一个模组的 id，与上游 {@code moduleName()} 的语义一致。 */
    public String moduleName() {
        return mods.get(0).getModId();
    }

    /**
     * 读取该模组文件的代码签名指纹。
     *
     * <p>本垫片不做签名校验，拿不到真实指纹；返回 {@link Optional#empty()} 会让模组把「未签名」当成校验通过。
     */
    public Optional<String> getCodeSigningFingerprint() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#getCodeSigningFingerprint：本垫片不做签名校验，返回 Optional.empty() 会让模组把「未签名」当成校验通过");
    }

    /**
     * 返回这个模组文件的 {@code mods.toml} 配置对象。
     *
     * <p>配置树在转换期被丢弃，返回 {@code null} 会让模组把「没有配置」当成配置已加载。
     */
    public IConfigurable getConfig() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#getConfig：mods.toml 原始树在转换期被丢弃，返回 null 会让模组把「没有配置」当成配置已加载");
    }

    /**
     * 列出指定的配置项。
     *
     * <p>配置列表来自 {@code mods.toml} 原始树，返回空列表会让模组以为没有声明任何配置文件。
     */
    public List<String> getConfigList(String[] paths) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#getConfigList：配置列表来自 mods.toml 原始树，返回空列表会让模组以为没有声明任何配置文件");
    }

    /**
     * 返回这个模组文件的自定义属性表。
     *
     * <p>文件属性来自 {@code mods.toml} 原始树，返回空 {@link Map} 会让模组把缺失属性当成显式配置为空。
     */
    public Map<String, Object> getFileProperties() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#getFileProperties：文件属性来自 mods.toml 原始树，返回空 Map 会让模组把缺失属性当成显式配置为空");
    }

    /**
     * 返回许可证声明串。
     *
     * <p>许可证来自 {@code mods.toml} 原始树，返回空串会让模组把「未声明」当成已声明。
     */
    public String getLicense() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#getLicense：许可证来自 mods.toml 原始树，返回空串会让模组把「未声明」当成已声明");
    }

    /**
     * 读取这个模组文件的信任数据。
     *
     * <p>信任数据来自签名校验链路，返回 {@link Optional#empty()} 会让「不可信」与「未校验」混为一谈。
     */
    public Optional<String> getTrustData() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#getTrustData：信任数据来自签名校验链路，返回 Optional.empty() 会让「不可信」与「未校验」混为一谈");
    }

    /**
     * 判断许可证是否缺失。
     *
     * <p>许可证来自 {@code mods.toml} 原始树，返回 {@code false}（有许可证）会让模组放行一个没有许可证声明的模组。
     */
    public boolean missingLicense() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#missingLicense：许可证来自 mods.toml 原始树，返回 false（有许可证）会让模组放行一个没有许可证声明的模组");
    }

    /**
     * 列出这个模组文件所需的语言加载器。
     *
     * <p>声明来自 {@code mods.toml} 原始树，返回空列表会让模组跳过加载器的存在性检查。
     */
    public List<String> requiredLanguageLoaders() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#requiredLanguageLoaders：语言加载器声明来自 mods.toml 原始树，返回空列表会让模组跳过加载器的存在性检查");
    }

    /**
     * 判断该模组文件是否作为资源包加载。
     *
     * <p>标记来自 {@code mods.toml} 原始树，返回 {@code false} 会让模组把「作为资源包加载」当成「不作为」。
     */
    public boolean showAsResourcePack() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#showAsResourcePack：该标记来自 mods.toml 原始树，返回 false 会让模组把「作为资源包加载」当成「不作为」");
    }

    /**
     * 列出这个模组文件用到的服务。
     *
     * <p>服务声明来自 {@code mods.toml} 原始树，返回空列表会让模组跳过服务依赖检查。
     */
    public List<String> usesServices() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ModFileInfo#usesServices：服务声明来自 mods.toml 原始树，返回空列表会让模组跳过服务依赖检查");
    }
    // region forge1211gen net/minecraftforge/fml/loading/moddiscovery/ModFileInfo
    public static final java.lang.String NOT_A_FORGE_MOD_PROP = "__FORGE__not_a_forge_mod";
    public boolean isClientSideOnly() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModFileInfo#isClientSideOnly()Z");
    }
    public boolean showAsDataPack() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModFileInfo#showAsDataPack()Z");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/fml/loading/moddiscovery/ModFileInfo
    public java.util.Optional getConfigElement(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModFileInfo#getConfigElement(Ljava/lang/String;)Ljava/util/Optional;");
    }
    // endregion forge1211gen2
}
