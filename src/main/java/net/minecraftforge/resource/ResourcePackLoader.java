package net.minecraftforge.resource;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.resource.ResourcePackLoader}：
 * 「找到并加载 Forge/模组自己的资源包」的静态入口。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（{@code ResourceManagerHelper} 一族的参数）；本仓库对它没有成员调用。
 *
 * <p><b>实现了</b>：类型本身与常量 {@link #MOD_RESOURCE_PACK}（上游的资源包 id 字符串）。
 *
 * <p><b>没实现</b>：{@code init} / {@code getPackFinder} / {@code loadResourcePacks} 一族——
 * 它们要 Forge 的资源包目录扫描与 {@code IPackFinder} 协议。本宿主的资源包装配在引导链里
 * （{@code dev.unimute.boot}），不走 FML 这条；**不声明**它们 = 调用即 {@code NoSuchMethodError}。
 */
public final class ResourcePackLoader {

    /** 上游的模组资源包 id。 */
    public static final String MOD_RESOURCE_PACK = "mod_resources";

    private ResourcePackLoader() {
    }
}
