package net.neoforged.fml;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.fml.LogicalSide}（上游属 FancyModLoader）。
 *
 * <p>{@code LevelEvent} 用它回答「这个事件在逻辑客户端还是逻辑服务端」；枚举值与上游同序同值。
 */
public enum LogicalSide {
    CLIENT,
    SERVER
}
