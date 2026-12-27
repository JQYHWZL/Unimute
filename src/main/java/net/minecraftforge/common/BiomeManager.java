package net.minecraftforge.common;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import net.minecraft.class_5321;
import net.minecraft.class_1959;
import net.minecraft.class_1972;

public class BiomeManager {
    private static TrackedList<BiomeEntry>[] biomes = BiomeManager.setupBiomes();
    private static final List<class_5321<class_1959>> additionalOverworldBiomes = new ArrayList<class_5321<class_1959>>();
    private static final List<class_5321<class_1959>> additionalOverworldBiomesView = Collections.unmodifiableList(additionalOverworldBiomes);

    private static TrackedList<BiomeEntry>[] setupBiomes() {
        TrackedList[] currentBiomes = new TrackedList[BiomeType.values().length];
        currentBiomes[BiomeType.DESERT_LEGACY.ordinal()] = new TrackedList(new BiomeEntry((class_5321<class_1959>)class_1972.field_9424, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9409, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9471, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9451, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9420, 10));
        currentBiomes[BiomeType.DESERT.ordinal()] = new TrackedList(new BiomeEntry((class_5321<class_1959>)class_1972.field_9424, 30), new BiomeEntry((class_5321<class_1959>)class_1972.field_9449, 20), new BiomeEntry((class_5321<class_1959>)class_1972.field_9451, 10));
        currentBiomes[BiomeType.WARM.ordinal()] = new TrackedList(new BiomeEntry((class_5321<class_1959>)class_1972.field_9409, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9475, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9451, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9412, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9471, 10));
        currentBiomes[BiomeType.COOL.ordinal()] = new TrackedList(new BiomeEntry((class_5321<class_1959>)class_1972.field_9409, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9420, 10), new BiomeEntry((class_5321<class_1959>)class_1972.field_9451, 10));
        currentBiomes[BiomeType.ICY.ordinal()] = new TrackedList(new BiomeEntry((class_5321<class_1959>)class_1972.field_9454, 10));
        return currentBiomes;
    }

    public static void addAdditionalOverworldBiomes(class_5321<class_1959> biome) {
        if (!"minecraft".equals(biome.method_29177().method_12836()) && additionalOverworldBiomes.stream().noneMatch(entry -> entry.method_29177().equals((Object)biome.method_29177()))) {
            additionalOverworldBiomes.add(biome);
        }
    }

    public static boolean addBiome(BiomeType type, BiomeEntry entry) {
        TrackedList<BiomeEntry> list;
        int idx = type.ordinal();
        TrackedList<BiomeEntry> trackedList = list = idx > biomes.length ? null : biomes[idx];
        if (list != null) {
            additionalOverworldBiomes.add(entry.key);
            return list.add(entry);
        }
        return false;
    }

    public static boolean removeBiome(BiomeType type, BiomeEntry entry) {
        int idx = type.ordinal();
        TrackedList<BiomeEntry> list = idx > biomes.length ? null : biomes[idx];
        return list == null ? false : list.remove(entry);
    }

    public static List<class_5321<class_1959>> getAdditionalOverworldBiomes() {
        return additionalOverworldBiomesView;
    }

    public static ImmutableList<BiomeEntry> getBiomes(BiomeType type) {
        int idx = type.ordinal();
        TrackedList<BiomeEntry> list = idx >= biomes.length ? null : biomes[idx];
        return list != null ? ImmutableList.copyOf(list) : ImmutableList.of();
    }

    public static boolean isTypeListModded(BiomeType type) {
        int idx = type.ordinal();
        TrackedList<BiomeEntry> list = idx > biomes.length ? null : biomes[idx];
        return list == null ? false : list.isModded();
    }

    public static enum BiomeType {
        DESERT,
        DESERT_LEGACY,
        WARM,
        COOL,
        ICY;

    }

    private static class TrackedList<E>
    extends ArrayList<E> {
        private static final long serialVersionUID = 1L;
        private boolean isModded = false;

        @SafeVarargs
        private <T extends E> TrackedList(T ... c) {
            super(Arrays.asList(c));
        }

        @Override
        public E set(int index, E element) {
            this.isModded = true;
            return super.set(index, element);
        }

        @Override
        public boolean add(E e) {
            this.isModded = true;
            return super.add(e);
        }

        @Override
        public void add(int index, E element) {
            this.isModded = true;
            super.add(index, element);
        }

        @Override
        public E remove(int index) {
            this.isModded = true;
            return super.remove(index);
        }

        @Override
        public boolean remove(Object o) {
            this.isModded = true;
            return super.remove(o);
        }

        @Override
        public void clear() {
            this.isModded = true;
            super.clear();
        }

        @Override
        public boolean addAll(Collection<? extends E> c) {
            this.isModded = true;
            return super.addAll(c);
        }

        @Override
        public boolean addAll(int index, Collection<? extends E> c) {
            this.isModded = true;
            return super.addAll(index, c);
        }

        @Override
        public boolean removeAll(Collection<?> c) {
            this.isModded = true;
            return super.removeAll(c);
        }

        @Override
        public boolean retainAll(Collection<?> c) {
            this.isModded = true;
            return super.retainAll(c);
        }

        public boolean isModded() {
            return this.isModded;
        }
    }

    public static class BiomeEntry {
        private final class_5321<class_1959> key;

        public BiomeEntry(class_5321<class_1959> key, int weight) {
            this.key = key;
        }

        public class_5321<class_1959> getKey() {
            return this.key;
        }
    }
}
