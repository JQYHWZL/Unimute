package net.neoforged.neoforge.gametest;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.gametest.GameTestHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/gametest/GameTestHooks.java}。
 * <p>本类承载注入点面引用的 2 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class GameTestHooks {
    private GameTestHooks() {
    }

    /** 上游成员 {@code isGametestEnabled()Z}；语义未实现，调用即抛。 */
    public static boolean isGametestEnabled() {
        return Boolean.getBoolean("neoforge.enableGameTest") || isGametestServer();
    }

    public static boolean isGametestServer() {
        return Boolean.getBoolean("neoforge.gameTestServer");
    }

    /** 上游成员 {@code prefixGameTestTemplate(Ljava/lang/reflect/Method;)Z}；语义未实现，调用即抛。 */
    public static boolean prefixGameTestTemplate(java.lang.reflect.Method method) {
        PrefixGameTestTemplate annotation = method.getAnnotation(PrefixGameTestTemplate.class);
        if (annotation == null) {
            annotation = method.getDeclaringClass().getAnnotation(PrefixGameTestTemplate.class);
        }
        return annotation == null || annotation.value();
    }
}
