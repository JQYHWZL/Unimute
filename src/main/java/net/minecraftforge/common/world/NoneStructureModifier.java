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
    public void modify(class_6880<class_3195> structure, StructureModifier.Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
    }

    @Override
    public Codec<? extends StructureModifier> codec() {
        return ForgeMod.NONE_STRUCTURE_MODIFIER_TYPE.get();
    }
}
