package net.minecraftforge.registries.holdersets;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.class_6880;
import net.minecraft.class_6885;
import net.minecraft.class_2378;
import net.minecraft.class_6898;
import net.minecraft.class_5321;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.registries.holdersets.CompositeHolderSet;
import net.minecraftforge.registries.holdersets.HolderSetType;
import net.minecraftforge.registries.holdersets.ICustomHolderSet;

public class AndHolderSet<T>
extends CompositeHolderSet<T> {
    public static <T> Codec<? extends ICustomHolderSet<T>> codec(class_5321<? extends class_2378<T>> registryKey, Codec<class_6880<T>> holderCodec, boolean forceList) {
        return class_6898.method_40388(registryKey, holderCodec, (boolean)forceList).listOf().xmap(AndHolderSet::new, CompositeHolderSet::homogenize).fieldOf("values").codec();
    }

    public AndHolderSet(List<class_6885<T>> values) {
        super(values);
    }

    @Override
    public HolderSetType type() {
        return (net.minecraftforge.registries.holdersets.HolderSetType) ForgeMod.AND_HOLDER_SET.get();
    }

    @Override
    protected Set<class_6880<T>> createSet() {
        List<class_6885<T>> components = this.getComponents();
        if (components.size() < 1) {
            return Set.of();
        }
        if (components.size() == 1) {
            return components.get(0).method_40239().collect(Collectors.toSet());
        }
        List<class_6885<T>> remainingComponents = components.subList(1, components.size());
        return components.get(0).method_40239().filter(holder -> remainingComponents.stream().allMatch(holderset -> holderset.method_40241(holder))).collect(Collectors.toSet());
    }

    public String toString() {
        return "AndSet[" + String.valueOf(this.getComponents()) + "]";
    }
}
