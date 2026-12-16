package net.neoforged.bus.api;

/**
 * 事件优先级（{@code net.neoforged.bus.api.EventPriority}）。
 *
 * <p><b>版本线</b>：{@code net.neoforged} 是 <b>1.21.1 线</b>的包名，<b>1.20.1 线不存在这个命名空间</b>——1.20.1 的 NeoForge 是 Forge 的软分叉，包名仍是 {@code net.minecraftforge}。真实源码树复算：{@code NeoForge@1.20.1} 826 个 java 里 {@code net/neoforged} 0 个、{@code FancyModLoader@1.20.1} 173 个里 0 个；对照 1.21.1 线同一仓库 1311/221 个全在该包下。判定与原文见 {@code tools/classgate/shims/neoforged/DECISIONS.tsv} 与同目录 {@code README.md}。
 *
 * <p>已实现：五个常量，名字与声明顺序与上游一致。未实现成员：无。
 */
public enum EventPriority {
    /** 最先。 */
    HIGHEST,
    /** 次先。 */
    HIGH,
    /** 默认。 */
    NORMAL,
    /** 次后。 */
    LOW,
    /** 最后。 */
    LOWEST
}
