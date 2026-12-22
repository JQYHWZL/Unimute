package net.minecraftforge.resource;

import java.util.Optional;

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
public class ResourcePackLoader {

    /** 上游的模组资源包 id。 */
    public static final String MOD_RESOURCE_PACK = "mod_resources";

    public ResourcePackLoader() {
    }

    /**
     * 上游 {@code getPackFor(String)}：按名字在已加载的模组资源包里找对应包。
     *
     * <p>本宿主的资源包装配在引导链里，不走 FML 的 {@code IPackFinder} 协议；返回空
     * {@code Optional} 会让模组以为资源包没找到而静默少加载资源，因此带码抛。
     */
    public static Optional<?> getPackFor(String name) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 ResourcePackLoader#getPackFor：本宿主的资源包装配走引导链、"
                + "不走 FML 的 IPackFinder，返回空 Optional 会让模组以为资源包没找到而静默少加载资源");
    }
}
