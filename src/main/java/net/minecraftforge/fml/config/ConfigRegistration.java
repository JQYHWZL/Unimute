package net.minecraftforge.fml.config;

import java.util.Objects;

/**
 * 把「容器里那份登记」同步到「读盘账本」——**一个入口，两条路都从这里过**。
 *
 * <h2>为什么需要它（真实事故，2026-12-18 实测）</h2>
 *
 * <p>`ModLoadingContext#registerConfig` 的垫片把配置写进 {@code ModContainer#addConfig}（容器），
 * 而读盘那一步 {@code ModConfigLoading.load} 遍历的是 {@link ConfigTracker#configSets()}（账本）。
 * <b>两张表，谁也不喂谁</b>：模组按上游写法登记 → 容器里有、账本里空 → 台账永远是
 * 「这一轮没有模组登记配置文件」→ **TOML 永远不会被读**。探针模组实测：入口点跑过
 * （{@code entrypoints ran=1}）、{@code modclass … entrypoint=example.probe.ProbeMod present=true}，
 * 而 `mod-config none`，`config/probe-common.toml` 里的值一次都没出现。
 *
 * <p>所以容器写入之后必须走这一条；反过来账本不许有第二个写入点——两个写入点就是两张表的老路。
 *
 * <p>同名文件的冲突判据留在 {@link ConfigTracker#trackConfig(ModConfig)} 里（不同模组抢同一个文件，
 * 同一模组把同一文件登记成两种类型：真冲突照上游拒绝；同一模组同一类型的同名配置重复登记按幂等收下），
 * 这里不重复判，只做「同一份对象不重复登记」这一层幂等。
 */
public final class ConfigRegistration {

    private ConfigRegistration() {}

    /**
     * 把一份配置登记进读盘账本。
     *
     * @param config 刚被容器收下的那份配置；同一对象重复登记是幂等的，
     *               同名不同对象交给 {@link ConfigTracker#trackConfig(ModConfig)} 的冲突判据
     */
    public static void track(ModConfig config) {
        ModConfig registered = Objects.requireNonNull(config, "config");
        if (ConfigTracker.INSTANCE.fileMap().get(registered.getFileName()) == registered) {
            return;
        }
        ConfigTracker.INSTANCE.trackConfig(registered);
    }
}
