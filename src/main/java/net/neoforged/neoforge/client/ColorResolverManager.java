package net.neoforged.neoforge.client;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.client.ColorResolverManager}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/client/ColorResolverManager.java}。
 * <p>本类承载注入点面引用的 1 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class ColorResolverManager {
    private ColorResolverManager() {
    }

    /** 上游成员 {@code registerBlockTintCaches(Lnet/minecraft/class_638;Ljava/util/Map;)V}；语义未实现，调用即抛。 */
    private static final java.util.List<net.minecraft.class_6539> colorResolvers = new java.util.ArrayList<>();

    public static void registerBlockTintCaches(net.minecraft.class_638 p0, java.util.Map p1) {
        for (net.minecraft.class_6539 resolver : colorResolvers) {
            p1.put(resolver, new net.minecraft.class_4700(pos -> p0.method_23780(pos, resolver)));
        }
    }
}
