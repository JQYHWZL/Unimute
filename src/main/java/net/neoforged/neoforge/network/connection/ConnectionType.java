package net.neoforged.neoforge.network.connection;

/**
 * NeoForge 1.21.1 的 {@code ConnectionType}：这条连接的对端是不是 NeoForge 模组化连接。
 *
 * <p>与上游原文一致：{@code NEOFORGE} 走 NeoForge 的模组化通道协商，{@code OTHER} 是原版/其它平台，
 * 通道协商走 {@code MinecraftRegisterPayload}。
 */
public enum ConnectionType {
    NEOFORGE,
    OTHER;

    public boolean isOther() {
        return this == OTHER;
    }

    public boolean isNeoForge() {
        return this == NEOFORGE;
    }
}
