package net.minecraftforge.common.util;

import com.google.common.collect.Maps;
import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import net.minecraft.class_3218;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.FakePlayerFactory}：
 * 每个「(世界, 账号)」一份 {@link FakePlayer}，按 (ServerLevel, GameProfile) 缓存。
 *
 * <p>{@code getMinecraft(level)} 用的是固定账号 {@code [Minecraft]}（UUID
 * {@code 41C82C87-7AfB-4024-BA57-13D2C99CAE77}，与上游同一个字面量）；
 * {@code unloadLevel(level)} 在该世界关闭时把它的假玩家从缓存里摘掉（上游按 {@code level()} 比较）。
 */
public class FakePlayerFactory {

    private static final GameProfile MINECRAFT = new GameProfile(
            UUID.fromString("41C82C87-7AfB-4024-BA57-13D2C99CAE77"), "[Minecraft]");
    private static final Map<FakePlayerKey, FakePlayer> fakePlayers = Maps.newHashMap();

    public static FakePlayer getMinecraft(class_3218 level) {
        return get(level, MINECRAFT);
    }

    public static FakePlayer get(class_3218 level, GameProfile username) {
        FakePlayerKey key = new FakePlayerKey(level, username);
        return fakePlayers.computeIfAbsent(key, k -> new FakePlayer(k.level(), k.username()));
    }

    public static void unloadLevel(class_3218 level) {
        fakePlayers.entrySet().removeIf(entry -> entry.getValue().method_37908() == level);
    }

    private record FakePlayerKey(class_3218 level, GameProfile username) {
    }
}
