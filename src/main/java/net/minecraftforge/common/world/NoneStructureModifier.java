package net.minecraftforge.common.world;

import com.mojang.serialization.Codec;
import net.minecraft.class_6880;
import net.minecraft.class_3195;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.world.ModifiableStructureInfo;
import net.minecraftforge.common.world.StructureModifier;

public class NoneStructureModifier
implements StructureModifier {
    public static final NoneStructureModifier INSTANCE = new NoneStructureModifier();

    @Override
    public void modify(class_6880 structure, StructureModifier.Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
    }

    @Override
    public Codec codec() {
        return (Codec) ForgeMod.NONE_STRUCTURE_MODIFIER_TYPE.get();
    }
    // region forge1211gen net/minecraftforge/common/world/NoneStructureModifier
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
}
