package net.minecraftforge.registries.holdersets;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.class_156;
import net.minecraft.class_6880;
import net.minecraft.class_7225;
import net.minecraft.class_7876;
import net.minecraft.class_7871;
import net.minecraft.class_2378;
import net.minecraft.class_6903;
import net.minecraft.class_5321;
import net.minecraft.class_6862;
import net.minecraft.class_5819;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.registries.holdersets.HolderSetType;
import net.minecraftforge.registries.holdersets.ICustomHolderSet;

public record AnyHolderSet<T>(class_7225.class_7226<T> registryLookup) implements ICustomHolderSet<T>
{
    public static <T> Codec<? extends ICustomHolderSet<T>> codec(class_5321<? extends class_2378<T>> registryKey, Codec<class_6880<T>> holderCodec, boolean forceList) {
        return RecordCodecBuilder.create(instance -> instance.map(
                (class_7871<T> getter) -> new AnyHolderSet<T>((class_7225.class_7226<T>) getter),
                class_6903.method_46636(registryKey)));
    }

    @Override
    public HolderSetType type() {
        return (net.minecraftforge.registries.holdersets.HolderSetType) ForgeMod.ANY_HOLDER_SET.get();
    }

    public Iterator<class_6880<T>> iterator() {
        return this.method_40239().iterator();
    }

    public Stream<class_6880<T>> method_40239() {
        return this.registryLookup.method_42017().map(Function.identity());
    }

    public int method_40247() {
        return (int)this.method_40239().count();
    }

    public Either<class_6862<T>, List<class_6880<T>>> method_40248() {
        return Either.right(this.method_40239().toList());
    }

    public Optional<class_6880<T>> method_40243(class_5819 random) {
        return class_156.method_40083(this.method_40239().toList(), (class_5819)random);
    }

    public class_6880<T> method_40240(int i) {
        class_6880<T> holder;
        List<class_6880<T>> holders = this.method_40239().toList();
        class_6880<T> holder2 = holder = i >= holders.size() ? null : holders.get(i);
        if (holder == null) {
            throw new NoSuchElementException("No element " + i + " in registry " + String.valueOf(this.registryLookup.method_46765()));
        }
        return holder;
    }

    public boolean method_40241(class_6880<T> holder) {
        return holder.method_40230().map(key -> this.registryLookup.method_46754().anyMatch(arg_0 -> ((class_5321)key).equals(arg_0))).orElse(false);
    }

    public boolean method_46768(class_7876<T> holderOwner) {
        return this.registryLookup.method_46767(holderOwner);
    }

    public Optional<class_6862<T>> method_45925() {
        return Optional.empty();
    }

    @Override
    public String toString() {
        return "AnySet(" + String.valueOf(this.registryLookup.method_46765()) + ")";
    }
    // region forge1211gen net/minecraftforge/registries/holdersets/AnyHolderSet
    public boolean canSerializeIn(net.minecraft.class_7876 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#canSerializeIn(Lnet/minecraft/class_7876;)Z");
    }
    public boolean contains(net.minecraft.class_6880 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#contains(Lnet/minecraft/class_6880;)Z");
    }
    public java.util.Optional getRandomElement(net.minecraft.class_5819 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#getRandomElement(Lnet/minecraft/class_5819;)Ljava/util/Optional;");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/registries/holdersets/AnyHolderSet
    public net.minecraft.class_6880 get(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#get(I)Lnet/minecraft/class_6880;");
    }
    public int size() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#size()I");
    }
    public java.util.stream.Stream stream() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#stream()Ljava/util/stream/Stream;");
    }
    public com.mojang.datafixers.util.Either unwrap() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#unwrap()Lcom/mojang/datafixers/util/Either;");
    }
    public java.util.Optional unwrapKey() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.holdersets.AnyHolderSet#unwrapKey()Ljava/util/Optional;");
    }
    // endregion forge1211gen2
}
