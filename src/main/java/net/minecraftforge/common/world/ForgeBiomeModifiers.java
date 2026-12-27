package net.minecraftforge.common.world;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.class_1959;
import net.minecraft.class_2893;
import net.minecraft.class_5483;
import net.minecraft.class_6796;
import net.minecraft.class_6880;
import net.minecraft.class_6885;

/**
 * Forge 内置的几个 {@link BiomeModifier} 工厂（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.common.world.ForgeBiomeModifiers}，成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>四个嵌套 record（{@code AddFeaturesBiomeModifier}、{@code AddSpawnsBiomeModifier}、
 * {@code RemoveFeaturesBiomeModifier}、{@code RemoveSpawnsBiomeModifier}）的 {@code modify} 按上游字节实现：
 * 只在对应阶段（{@code ADD}/{@code REMOVE}）且 {@code biomes} 含该生物群系时动手；{@code singleSpawn} /
 * {@code allSteps} 两个静态工厂照上游实现。
 *
 * <p><b>没实现</b>：四个类的 {@code codec()}——上游取 {@code ForgeMod.*_BIOME_MODIFIER_TYPE.get()}（注册表对象），
 * 本仓的 {@code ForgeMod} 还没有这些字段，故带码抛 {@code SHIM_MEMBER_UNIMPLEMENTED}，不返回假 codec。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public final class ForgeBiomeModifiers {

    private ForgeBiomeModifiers() {
    }

    /**
     * 给生物群系加地物。{@code modify}：阶段 ADD 且命中该群系时，按 {@code step} 把每个 {@code feature}
     * 加进 {@code generationSettings}。
     */
    public record AddFeaturesBiomeModifier(class_6885<class_1959> biomes,
            class_6885<class_6796> features, class_2893.class_2895 step) implements BiomeModifier {

        @Override
        public void modify(class_6880<class_1959> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase == Phase.ADD && biomes.method_40241(biome)) {
                BiomeGenerationSettingsBuilder settings = builder.getGenerationSettings();
                features.forEach(feature -> settings.method_46676(step, feature));
            }
        }

        @Override
        public com.mojang.serialization.Codec<? extends BiomeModifier> codec() {
            throw new UnsupportedOperationException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " ForgeBiomeModifiers$AddFeaturesBiomeModifier#codec：ForgeMod 的注册表对象字段尚未落地");
        }
            // region forge1211gen net/minecraftforge/common/world/ForgeBiomeModifiers$AddFeaturesBiomeModifier
        public static final com.mojang.serialization.MapCodec CODEC = null;
        // endregion forge1211gen
    }

    /**
     * 给生物群系加刷怪。{@code modify}：阶段 ADD 且命中该群系时，把每个 spawner 按其类别加进刷怪设置；
     * {@code singleSpawn} 照上游折成单元素表。
     */
    public record AddSpawnsBiomeModifier(class_6885<class_1959> biomes,
            List<class_5483.class_1964> spawners) implements BiomeModifier {

        public static AddSpawnsBiomeModifier singleSpawn(class_6885<class_1959> biomes,
                class_5483.class_1964 spawner) {
            return new AddSpawnsBiomeModifier(biomes, List.of(spawner));
        }

        @Override
        public void modify(class_6880<class_1959> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase == Phase.ADD && biomes.method_40241(biome)) {
                MobSpawnSettingsBuilder settings = builder.getMobSpawnSettings();
                for (class_5483.class_1964 spawner : spawners) {
                    settings.method_31011(spawner.field_9389.method_5891(), spawner);
                }
            }
        }

        @Override
        public com.mojang.serialization.Codec<? extends BiomeModifier> codec() {
            throw new UnsupportedOperationException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " ForgeBiomeModifiers$AddSpawnsBiomeModifier#codec：ForgeMod 的注册表对象字段尚未落地");
        }
            // region forge1211gen net/minecraftforge/common/world/ForgeBiomeModifiers$AddSpawnsBiomeModifier
        public static final com.mojang.serialization.MapCodec CODEC = null;
        // endregion forge1211gen
    }

    /**
     * 从生物群系移除地物。{@code modify}：阶段 REMOVE 且命中该群系时，对每个 {@code step} 从设置里删掉
     * {@code features} 里的项；{@code allSteps} 取 {@code EnumSet.allOf(Decoration.class)}（照上游）。
     */
    public record RemoveFeaturesBiomeModifier(class_6885<class_1959> biomes,
            class_6885<class_6796> features, Set<class_2893.class_2895> steps) implements BiomeModifier {

        public static RemoveFeaturesBiomeModifier allSteps(class_6885<class_1959> biomes,
                class_6885<class_6796> features) {
            return new RemoveFeaturesBiomeModifier(biomes, features,
                    java.util.EnumSet.allOf(class_2893.class_2895.class));
        }

        @Override
        public void modify(class_6880<class_1959> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase == Phase.REMOVE && biomes.method_40241(biome)) {
                BiomeGenerationSettingsBuilder settings = builder.getGenerationSettings();
                for (class_2893.class_2895 step : steps) {
                    settings.getFeatures(step).removeIf(features::method_40241);
                }
            }
        }

        @Override
        public com.mojang.serialization.Codec<? extends BiomeModifier> codec() {
            throw new UnsupportedOperationException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " ForgeBiomeModifiers$RemoveFeaturesBiomeModifier#codec：ForgeMod 的注册表对象字段尚未落地");
        }
            // region forge1211gen net/minecraftforge/common/world/ForgeBiomeModifiers$RemoveFeaturesBiomeModifier
        public static final com.mojang.serialization.MapCodec CODEC = null;
        // endregion forge1211gen
    }

    /**
     * 从生物群系移除刷怪。{@code modify}：阶段 REMOVE 且命中该群系时，遍历每个 {@code MobCategory}，
     * 把它刷怪表里「实体类型在 {@code entityTypes} 中」的条目删掉。实体类型的内建注册表查询
     * （上游 {@code ForgeRegistries.ENTITY_TYPES.getHolder}）本仓未接，故这一步带码抛。
     */
    public record RemoveSpawnsBiomeModifier(class_6885<class_1959> biomes,
            class_6885<?> entityTypes) implements BiomeModifier {

        @Override
        public void modify(class_6880<class_1959> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase == Phase.REMOVE && biomes.method_40241(biome)) {
                throw new UnsupportedOperationException(
                        dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                                + " ForgeBiomeModifiers$RemoveSpawnsBiomeModifier#modify：ForgeRegistries.ENTITY_TYPES.getHolder 尚未接入");
            }
        }

        @Override
        public com.mojang.serialization.Codec<? extends BiomeModifier> codec() {
            throw new UnsupportedOperationException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " ForgeBiomeModifiers$RemoveSpawnsBiomeModifier#codec：ForgeMod 的注册表对象字段尚未落地");
        }
            // region forge1211gen net/minecraftforge/common/world/ForgeBiomeModifiers$RemoveSpawnsBiomeModifier
        public static final com.mojang.serialization.MapCodec CODEC = null;
        // endregion forge1211gen
    }
}
