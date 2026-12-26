package net.neoforged.neoforge.network.payload;

import java.util.Set;
import net.minecraft.class_2960;

/**
 * NeoForge 1.21.1 的 {@code MinecraftRegisterPayload}（{@code minecraft:register} 通道表）：
 * 只承载通道 id 合集与 ID 常量；1.20.1 没有 1.21 的 {@code CustomPacketPayload}/{@code StreamCodec} 管线，
 * 编解码与封包未移植。
 */
public final class MinecraftRegisterPayload {

    public static final class_2960 ID = class_2960.method_60655("minecraft", "register");

    private final Set<class_2960> newChannels;

    public MinecraftRegisterPayload(Set<class_2960> newChannels) {
        this.newChannels = newChannels;
    }

    public Set<class_2960> newChannels() {
        return newChannels;
    }
}
