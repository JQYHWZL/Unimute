package net.minecraftforge.common.world;

import com.mojang.serialization.Codec;
import net.minecraft.class_6880;
import net.minecraft.class_1959;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

public class NoneBiomeModifier
implements BiomeModifier {
    public static final NoneBiomeModifier INSTANCE = new NoneBiomeModifier();

    @Override
    public void modify(class_6880<class_1959> biome, BiomeModifier.Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
    }

    @Override
    public Codec codec() {
        return (Codec) ForgeMod.NONE_BIOME_MODIFIER_TYPE.get();
    }
    // region forge1211gen2 net/minecraftforge/common/world/NoneBiomeModifier
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen2
}
