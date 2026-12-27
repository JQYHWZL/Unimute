package net.neoforged.neoforge.common;

/**
 * NeoForge 1.21.1 {@code net.neoforged.neoforge.common.MonsterRoomHooks$MobEntry} 的 1.20.1 视图声明
 * （独立文件以保持二进制名 {@code MonsterRoomHooks$MobEntry} 一致）。
 */
public record MonsterRoomHooks$MobEntry(net.minecraft.class_1299 type, net.minecraft.class_6007 weight)
        implements net.minecraft.class_6008 {
    @Override
    public net.minecraft.class_6007 method_34979() {
        return weight;
    }
}
