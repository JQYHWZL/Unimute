package net.minecraftforge.common.world;

import net.minecraft.class_1959;
import net.minecraft.class_6880;

/**
 * 生物群系改写器（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.common.world.BiomeModifier}，
 * 成员按 {@code javap -p -c} 对齐）。
 *
 * <p>上游接口：{@link #modify}（按阶段改一个生物群系）、{@link #codec()}（它的序列化 codec），
 * 以及嵌套枚举 {@link Phase}（五个阶段，顺序照 {@code $VALUES}：{@code BEFORE_EVERYTHING, ADD, REMOVE, MODIFY,
 * AFTER_EVERYTHING}）。本文件把这些声明与 {@link Phase} 按上游写全；{@code DIRECT_CODEC}/{@code REFERENCE_CODEC}/
 * {@code LIST_CODEC} 三个静态 codec 依赖注册表（{@code ForgeRegistries.BIOME_MODIFIER_SERIALIZERS}），
 * 本仓还没接，故不声明——缺成员比返回假 codec 好。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public interface BiomeModifier {

    com.mojang.serialization.Codec codec();

    void modify(class_6880<class_1959> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder);

    /** 上游 {@code BiomeModifier.Phase}：改写的先后阶段（顺序照上游 {@code $VALUES}）。 */
    enum Phase {
        BEFORE_EVERYTHING,
        ADD,
        REMOVE,
        MODIFY,
        AFTER_EVERYTHING
    }
}
