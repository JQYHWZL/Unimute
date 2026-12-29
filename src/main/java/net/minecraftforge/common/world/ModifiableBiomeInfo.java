package net.minecraftforge.common.world;

import net.minecraft.class_1959;
import net.minecraft.class_4763;
import net.minecraft.class_5483;
import net.minecraft.class_5485;

/**
 * 一个生物群系「可被模组改写」的那份信息（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.common.world.ModifiableBiomeInfo}，成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code class ModifiableBiomeInfo}：持有一份原始 {@link BiomeInfo} 与一份改写后的
 * {@code modifiedBiomeInfo}（初始为 {@code null}）；{@code get()} 在未改写时回原始值。
 * 本文件把嵌套的 {@code BiomeInfo}（record）与 {@code BiomeInfo.Builder} 按上游语义写全。
 *
 * <p><b>没实现</b>：{@code applyBiomeModifiers(Holder, List)} 要调 {@code BiomeModifier#modify}，
 * 而该成员在仓里生成的 {@code BiomeModifier} 接口上尚未落地（生成器线的 GENERABLE 行）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class ModifiableBiomeInfo {

    private final BiomeInfo originalBiomeInfo;

    private BiomeInfo modifiedBiomeInfo;

    public ModifiableBiomeInfo(BiomeInfo originalBiomeInfo) {
        this.originalBiomeInfo = originalBiomeInfo;
    }

    public BiomeInfo get() {
        return modifiedBiomeInfo == null ? originalBiomeInfo : modifiedBiomeInfo;
    }

    public BiomeInfo getOriginalBiomeInfo() {
        return originalBiomeInfo;
    }

    public BiomeInfo getModifiedBiomeInfo() {
        return modifiedBiomeInfo;
    }

    /**
     * 上游 {@code applyBiomeModifiers}：已改过一次就抛 {@link IllegalStateException}（一个群系只许改一次）；
     * 否则按 {@link BiomeModifier.Phase} 的先后把所有修饰器跑一遍，结果是新的 {@link BiomeInfo}。
     */
    public void applyBiomeModifiers(net.minecraft.class_6880<class_1959> biome,
            java.util.List<BiomeModifier> biomeModifiers) {
        if (this.modifiedBiomeInfo != null) {
            throw new IllegalStateException(String.format(java.util.Locale.ENGLISH, "Biome %s already modified", biome));
        }
        BiomeInfo original = this.getOriginalBiomeInfo();
        BiomeInfo.Builder builder = BiomeInfo.Builder.copyOf(original);
        for (BiomeModifier.Phase phase : BiomeModifier.Phase.values()) {
            for (BiomeModifier modifier : biomeModifiers) {
                modifier.modify(biome, phase, builder);
            }
        }
        this.modifiedBiomeInfo = builder.build();
    }

    /**
     * 上游 {@code ModifiableBiomeInfo.BiomeInfo}（record）：气候、效果、生成设置、刷怪设置四件。
     * 纯数据，构造器/访问器/equals/hashCode/toString 由 javac 生成。
     */
    public record BiomeInfo(class_1959.class_5482 climateSettings, class_4763 effects,
            class_5485 generationSettings, class_5483 mobSpawnSettings) {

        /**
         * 上游 {@code BiomeInfo.Builder}：四个可写构建器，{@code copyOf} 按原始值各拷一份，{@code build} 合成新 {@link BiomeInfo}。
         */
        public static class Builder {

            private final ClimateSettingsBuilder climateSettings;

            private final BiomeSpecialEffectsBuilder effects;

            private final BiomeGenerationSettingsBuilder generationSettings;

            private final MobSpawnSettingsBuilder mobSpawnSettings;

            private Builder(ClimateSettingsBuilder climateSettings, BiomeSpecialEffectsBuilder effects,
                    BiomeGenerationSettingsBuilder generationSettings, MobSpawnSettingsBuilder mobSpawnSettings) {
                this.climateSettings = climateSettings;
                this.effects = effects;
                this.generationSettings = generationSettings;
                this.mobSpawnSettings = mobSpawnSettings;
            }

            public static Builder copyOf(BiomeInfo info) {
                return new Builder(
                        ClimateSettingsBuilder.copyOf(info.climateSettings()),
                        BiomeSpecialEffectsBuilder.copyOf(info.effects()),
                        BiomeGenerationSettingsBuilder.copyOf(info.generationSettings()),
                        new MobSpawnSettingsBuilder(info.mobSpawnSettings()));
            }

            public BiomeInfo build() {
                return new BiomeInfo(
                        climateSettings.build(),
                        effects.method_24391(),
                        generationSettings.method_46671(),
                        mobSpawnSettings.method_31007());
            }

            public ClimateSettingsBuilder getClimateSettings() {
                return climateSettings;
            }

            public BiomeSpecialEffectsBuilder getSpecialEffects() {
                return effects;
            }

            public BiomeGenerationSettingsBuilder getGenerationSettings() {
                return generationSettings;
            }

            public MobSpawnSettingsBuilder getMobSpawnSettings() {
                return mobSpawnSettings;
            }
        }
    }
}
