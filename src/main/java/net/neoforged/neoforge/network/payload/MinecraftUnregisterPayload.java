package net.neoforged.neoforge.network.payload;

import java.util.Set;
import net.minecraft.class_2960;

/**
 * NeoForge 1.21.1 的 {@code MinecraftUnregisterPayload}（{@code minecraft:unregister} 通道表）：同
 * {@link MinecraftRegisterPayload}，只承载 id 常量与通道集合，编解码未移植。
 */
public final class MinecraftUnregisterPayload {

    public static final class_2960 ID = class_2960.method_60655("minecraft", "unregister");

    private final Set<class_2960> forgottenChannels;

    public MinecraftUnregisterPayload(Set<class_2960> forgottenChannels) {
        this.forgottenChannels = forgottenChannels;
    }

    public Set<class_2960> forgottenChannels() {
        return forgottenChannels;
    }
}
