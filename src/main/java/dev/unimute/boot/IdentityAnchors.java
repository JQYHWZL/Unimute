package dev.unimute.boot;

import java.util.Collection;
import java.util.Locale;

/**
 * 类身份与平台可见性的锚点：哪一批「宿主提供的 API」在上游某一加载器线上根本不存在。
 *
 * <p><b>为什么需要这一格。</b>{@code net.fabricmc.loader.api.FabricLoader} 这一族是宿主为 Fabric 模组
 * 垫的身份查询面。上游 Forge / NeoForge 运行时不装 Fabric Loader，这些类在那一线上不存在——
 * 模组按「这个类在不在」判定平台（BadOptimizations 的 {@code PlatformMethods.find()} 正是这样：
 * 先看 MixinService 类名，再问 FabricLoader 在不在，最后问 ModList 在不在）。
 * 我们一个进程里同时装着两边的垫片，若不按制品来源格式收口，一件 Forge 制品会探到 FabricLoader
 * 并走 Fabric 分支，最终在 Forge 线上调用一个不存在的类。
 *
 * <p>收口只作用于**宿主垫片**：制品自己带的同名类（{@code defines(...)} 为真）不受影响，
 * 与上游「模组自带什么就是什么」一致；来源格式未知（夹具、旧工厂的 {@code unknown}）时不隐藏，
 * 行为与改动前相同。
 *
 * <p>这个类只放判据与文案，不持有状态：判据的唯一输入是制品来源格式（UMIR 的 {@code sourceLoader}），
 * 不在文件名或字节内容上二次猜测。
 */
public final class IdentityAnchors {

    private IdentityAnchors() {
    }

    /** Fabric Loader 的模组侧 API 包前缀（点分二进制名）：上游 Forge / NeoForge 运行时没有这一族。 */
    public static final java.util.List<String> FABRIC_LOADER_API_PREFIXES = java.util.List.of("net.fabricmc.loader.api.");

    /** 这个来源格式是不是 Forge 线（Forge / NeoForge）；大小写与空白按 IR 归一后的写法收。 */
    public static boolean forgeLine(String sourceLoader) {
        String normalized = java.util.Objects.requireNonNull(sourceLoader, "sourceLoader")
                .trim().toLowerCase(Locale.ROOT);
        return normalized.equals("forge") || normalized.equals("neoforge");
    }

    /**
     * 这一批制品来源格式下，{@code binaryName} 是否属于「上游那一线根本不存在的宿主 API」。
     *
     * <p>只有<strong>全部</strong>来源格式都是 Forge 线时才收口：同名的多个模组里只要有一件是
     * Fabric 线（共存房间里的多格式变体），这个类在进程里就必须可用——那时收口会把合法模组一起挡掉。
     * 格式表为空（未知来源的旧工厂 / 夹具）时同样不收口，行为与改动前相同。
     */
    public static boolean platformAbsent(String binaryName, Collection<String> sourceLoaders) {
        java.util.Objects.requireNonNull(binaryName, "binaryName");
        java.util.Objects.requireNonNull(sourceLoaders, "sourceLoaders");
        boolean allForge = !sourceLoaders.isEmpty();
        for (String sourceLoader : sourceLoaders) {
            allForge = allForge && forgeLine(sourceLoader);
        }
        boolean fabricLoaderApi = false;
        for (String prefix : FABRIC_LOADER_API_PREFIXES) {
            fabricLoaderApi = fabricLoaderApi || binaryName.startsWith(prefix);
        }
        return allForge && fabricLoaderApi;
    }

    /** 收口时 {@code ClassNotFoundException} 的消息：点名缺哪个类、依据是哪种来源格式（不编造「制品写错」）。 */
    public static String platformAbsentReason(String binaryName, Collection<String> sourceLoaders) {
        return "上游 Forge/NeoForge 运行时不存在 Fabric Loader API：" + binaryName
                + " 不在这一线的可见范围内（制品来源格式=" + sourceLoaders
                + "，宿主不向 Forge 线制品提供 Fabric 身份查询垫片；模组探测该 API 应当得到「没有」）";
    }
}
