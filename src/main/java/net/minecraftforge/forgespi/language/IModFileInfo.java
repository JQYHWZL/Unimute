package net.minecraftforge.forgespi.language;

import java.util.List;
import net.minecraftforge.forgespi.locating.IModFile;

/**
 * 一个模组文件（{@code .jar}）声明的元数据视图（对标 Forge 1.20.1-47.4.28 附带的
 * {@code forgespi 7.0.1} 的 {@code net.minecraftforge.forgespi.language.IModFileInfo}）。
 *
 * <p>上游这个接口的成员是（{@code javap -p -s} 原文）：{@code getMods()}、
 * {@code getFile()}、{@code getLicense()}、{@code getConfigElement(String...)}、
 * {@code getConfigList(String...)}、{@code getConfig()}、{@code requiredLanguageLoaders()}、
 * {@code showAsResourcePack()}、{@code getFileProperties()}、{@code moduleName()}、
 * {@code versionString()}、{@code usesServices()}。
 *
 * <p><b>已实现</b>：{@link #getMods()}（这个文件里声明的模组）、{@link #getFile()}（一个真实的
 * {@code IModFile}，见 {@code net.minecraftforge.fml.loading.moddiscovery.ModFile}）、
 * {@link #versionString()}（第一个模组的版本串，上游字节码就是这个表达式）。
 *
 * <p><b>承载不了的成员：声明 + 带码抛</b>（2026-12-23 改）：垫片公开面按上游保留，**每一个成员要么答真值、要么抛**。
 * {@code getConfig()}、{@code getFileProperties()}、{@code moduleName()}、{@code requiredLanguageLoaders()}、
 * {@code showAsResourcePack()}、{@code usesServices()} 读的是 {@code mods.toml} 的原始树，而转换期把这类
 * 展示性键作为「已识别但不承载」丢掉了（{@code UmIr.Identity.ignoredKeys}）；运行期手里没有这些值，
 * 编一个空串或空表就是假值。此前它们不声明、让调用方在链接期拿 {@code NoSuchMethodError}；
 * 现在改成 {@code default} 方法**带码抛**（{@code SHIM_MEMBER_UNIMPLEMENTED}）：
 * 失败点相同、但读日志的人能直接看到「这个键在转换期被丢掉了」，而不是一句没有上下文的链接错误。
 */
public interface IModFileInfo {

    /** 这个文件里声明的全部模组。 */
    List<IModInfo> getMods();

    /**
     * 这个文件本身（上游 {@code javap -p -s}: {@code ()Lnet/minecraftforge/forgespi/locating/IModFile;}）。
     *
     * <p>语料里它是被引用最多的那一项（9 处：Patchouli、PuzzlesLib、Steam_Rails）：模组拿它去
     * {@code getFilePath()} / {@code findResource(...)} / {@code getSecureJar().getRootPath()}。
     * 我们交出去的是真实制品的视图，不是占位对象。
     */
    IModFile getFile();

    /**
     * 这个文件的版本串（上游 {@code javap -p -s}: {@code ()Ljava/lang/String;}）。
     *
     * <p>它的语义由实现决定，而且是<b>第一个模组的版本</b>——见
     * {@code ModFileInfo#versionString} 的上游字节码：{@code getMods().get(0).getVersion().toString()}。
     * 不是「Forge 版本」、也不是「MC 版本」：模组 {@code InfoGetManager} 拿它去显示/比对，
     * 我们自己编一个 {@code 47.4.28} 就会让它显示成错的版本。
     */
    String versionString();

    // ---- 承载不了的成员（声明 + 带码抛，原因见类注释） ----

    /** 上游 {@code getConfig()}：{@code mods.toml} 里 {@code [[mods]]} 的配置段。 */
    default IConfigurable getConfig() {
        throw notCarried("getConfig()");
    }

    /** 上游 {@code getFileProperties()}：文件级属性表（{@code mods.toml} 的 {@code [properties]}）。 */
    default java.util.Map<String, Object> getFileProperties() {
        throw notCarried("getFileProperties()");
    }

    /** 上游 {@code moduleName()}：JPMS 模块名。 */
    default String moduleName() {
        throw notCarried("moduleName()");
    }

    /** 上游 {@code requiredLanguageLoaders()}：这个文件要求的语言加载器。 */
    default java.util.List<?> requiredLanguageLoaders() {
        throw notCarried("requiredLanguageLoaders()");
    }

    /** 上游 {@code showAsResourcePack()}：这个文件要不要在资源包列表里露出来。 */
    default boolean showAsResourcePack() {
        throw notCarried("showAsResourcePack()");
    }

    /** 上游 {@code usesServices()}：这个文件用到的 {@code ServiceLoader} 接口。 */
    default java.util.List<?> usesServices() {
        throw notCarried("usesServices()");
    }

    /**
     * 同一句拒绝：私有，不进公开面（上游没有这个名字；公开出来就是凭空多一个可见成员）。
     */
    private static UnsupportedOperationException notCarried(String member) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "IModFileInfo#" + member + "：{@code mods.toml} 的这一格在转换期被当作展示性键丢掉"
                        + "（UmIr.Identity.ignoredKeys），运行期没有真值可答；编空串/空表就是假值，所以带码拒绝");
    }
}
