package net.neoforged.fml;

/**
 * 模组容器（{@code net.neoforged.fml.ModContainer} 的只读面）。
 *
 * <p><b>版本线</b>：{@code net.neoforged} 是 <b>1.21.1 线</b>的包名，<b>1.20.1 线不存在这个命名空间</b>——1.20.1 的 NeoForge 是 Forge 的软分叉，包名仍是 {@code net.minecraftforge}。真实源码树复算：{@code NeoForge@1.20.1} 826 个 java 里 {@code net/neoforged} 0 个、{@code FancyModLoader@1.20.1} 173 个里 0 个；对照 1.21.1 线同一仓库 1311/221 个全在该包下。判定与原文见 {@code tools/classgate/shims/neoforged/DECISIONS.tsv} 与同目录 {@code README.md}。
 *
 * <p>已实现：{@link #getModId()}。未实现的成员不在此声明——返回假值会让模组按错误状态分支。
 */
public interface ModContainer {

    /** 模组 id。 */
    String getModId();
}
