package net.neoforged.neoforge.common;

import java.util.List;
import net.minecraft.class_1299;
import net.minecraft.class_5819;
import net.minecraft.class_6007;
import net.minecraft.class_6011;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.common.MonsterRoomHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/common/MonsterRoomHooks.java}。
 * <p>1.21.1 上游的刷怪笼生物表来自 DataMap（{@code monster_room_mobs}）；1.20.1 编译视图没有
 * DataMap 子系统，这里使用 NeoForge 内置数据表 {@code monster_room_mobs.json} 的默认值
 * （zombie 200 / skeleton 100 / spider 100），按原版权重随机抽取。
 */
public final class MonsterRoomHooks {
    private static final List<MonsterRoomHooks$MobEntry> monsterRoomMobs = List.of(
            new MonsterRoomHooks$MobEntry(class_1299.field_6051, class_6007.method_34977(200)),
            new MonsterRoomHooks$MobEntry(class_1299.field_6137, class_6007.method_34977(100)),
            new MonsterRoomHooks$MobEntry(class_1299.field_6079, class_6007.method_34977(100)));

    private MonsterRoomHooks() {
    }

    /** 上游 {@code getRandomMonsterRoomMob}：按权重从刷怪笼生物表里取一个实体类型。 */
    public static class_1299 getRandomMonsterRoomMob(class_5819 p0) {
        return class_6011.method_34986(p0, monsterRoomMobs).orElseThrow().type();
    }
}
