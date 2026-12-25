package net.minecraftforge.registries.holdersets;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.class_156;
import net.minecraft.class_2378;
import net.minecraft.class_5321;
import net.minecraft.class_5699;
import net.minecraft.class_5819;
import net.minecraft.class_6862;
import net.minecraft.class_6880;
import net.minecraft.class_6885;
import net.minecraft.class_6903;
import net.minecraft.class_7225;
import net.minecraft.class_7876;

/**
 * 上游 {@code net.minecraftforge.registries.holdersets.AnyHolderSet}：代表某张注册表的全部条目。
 *
 * <p>json 形态 {@code {"type": "forge:any"}}。行为按 47.4.28 universal jar 字节码实现：
 * 元素流来自 {@code RegistryLookup#listElements}；{@code contains} 用 {@code listElementIds}
 * 比对条目键；{@code get(i)} 越界按上游抛 {@link NoSuchElementException}。
 *
 * <p>上游 {@code codec(...)} 走的是 Forge 给 {@code RegistryOps} 补的
 * {@code retrieveRegistryLookup(ResourceKey)}（补丁成员，不在原版字节里）。这里用原版
 * {@code ExtraCodecs#retrieveContext} 加 {@code RegistryOps#lookup(ResourceKey)} 写出同一份语义，
 * 不依赖那条补丁。
 */
public record AnyHolderSet<T>(class_7225.class_7226<T> registryLookup) implements ICustomHolderSet<T> {

    private static final HolderSetType TYPE = new HolderSetType() {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Codec makeCodec(class_5321 registryKey, Codec holderCodec, boolean forceList) {
            return AnyHolderSet.codec((class_5321) registryKey, (Codec) holderCodec, forceList);
        }
    };

    private static <E> MapCodec<class_7225.class_7226<E>> retrieveRegistryLookup(
            class_5321<? extends class_2378<? extends E>> registryKey) {
        return class_5699.method_40110(ops -> {
            if (!(ops instanceof class_6903<?> registryOps)) {
                return DataResult.error(() -> "Not a registry ops");
            }
            return registryOps.method_46634(registryKey).map(getter -> {
                if (!(getter instanceof class_7225.class_7226<?> lookup)) {
                    return DataResult.<class_7225.class_7226<E>>error(
                            () -> "Found holder getter but was not a registry lookup for " + registryKey);
                }
                @SuppressWarnings("unchecked")
                class_7225.class_7226<E> cast = (class_7225.class_7226<E>) lookup;
                return DataResult.success(cast);
            }).orElseGet(() -> DataResult.error(() -> "Unknown registry: " + registryKey));
        });
    }

    public static <T> Codec<? extends ICustomHolderSet<T>> codec(
            class_5321<? extends class_2378<T>> registryKey, Codec<class_6880<T>> holderCodec, boolean forceList) {
        return retrieveRegistryLookup(registryKey).xmap(AnyHolderSet::new, AnyHolderSet::registryLookup).codec();
    }

    @Override
    public HolderSetType type() {
        return TYPE;
    }

    @Override
    public Iterator<class_6880<T>> iterator() {
        return this.method_40239().iterator();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Stream<class_6880<T>> method_40239() {
        return registryLookup.method_42017().map(holder -> (class_6880<T>) holder);
    }

    @Override
    public int method_40247() {
        return (int) this.method_40239().count();
    }

    @Override
    public Either<class_6862<T>, List<class_6880<T>>> method_40248() {
        return Either.right(this.method_40239().toList());
    }

    @Override
    public Optional<class_6880<T>> method_40243(class_5819 random) {
        return class_156.method_40083(this.method_40239().toList(), random);
    }

    @Override
    public class_6880<T> method_40240(int index) {
        List<class_6880<T>> holders = this.method_40239().toList();
        class_6880<T> holder = index >= holders.size() ? null : holders.get(index);
        if (holder == null) {
            throw new NoSuchElementException("No element " + index + " in registry " + registryLookup.method_46765());
        }
        return holder;
    }

    @Override
    public boolean method_40241(class_6880<T> holder) {
        return holder.method_40230()
                .map(key -> registryLookup.method_46754().anyMatch(key::equals))
                .orElse(false);
    }

    @Override
    public boolean method_46768(class_7876<T> holderOwner) {
        return registryLookup.method_46767(holderOwner);
    }

    @Override
    public Optional<class_6862<T>> method_45925() {
        return Optional.empty();
    }

    @Override
    public String toString() {
        return "AnySet(" + registryLookup.method_46765() + ")";
    }
}
