package net.minecraftforge.resource;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.class_3288;
import net.minecraft.class_3283;
import net.minecraft.class_3285;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.resource.PathPackResources;
import org.jetbrains.annotations.NotNull;

public class ResourcePackLoader {
    private static Map<IModFile, PathPackResources> modResourcePacks;

    public static Optional<PathPackResources> getPackFor(String modId) {
        return Optional.ofNullable(ModList.get().getModFileById(modId)).map(IModFileInfo::getFile).map(mf -> modResourcePacks.get(mf));
    }

    @Deprecated
    public static void loadResourcePacks(class_3283 resourcePacks, BiFunction<Map<IModFile, ? extends PathPackResources>, BiConsumer<? super PathPackResources, class_3288>, ? extends class_3285> packFinder) {
        ResourcePackLoader.loadResourcePacks(resourcePacks, (Map<IModFile, ? extends PathPackResources> map) -> (class_3285)packFinder.apply((Map<IModFile, ? extends PathPackResources>)map, (rp, p) -> {}));
    }

    public static void loadResourcePacks(class_3283 resourcePacks, Function<Map<IModFile, ? extends PathPackResources>, ? extends class_3285> packFinder) {
        modResourcePacks = ModList.get().getModFiles().stream()
                .filter(mf -> mf.requiredLanguageLoaders().stream()
                        .map(spec -> ((IModFileInfo.LanguageSpec) spec).languageName())
                        .noneMatch("minecraft"::equals))
                .map(mf -> Pair.of(mf, createPackForMod(mf)))
                .collect(Collectors.toMap(p -> p.getFirst().getFile(), Pair::getSecond, (u, v) -> {
                    throw new IllegalStateException(String.format(Locale.ENGLISH, "Duplicate key %s", u));
                }, LinkedHashMap::new));
        addSource(resourcePacks, packFinder.apply(modResourcePacks));
    }

    /**
     * 上游 {@code PackRepository#addPackFinder}：Forge 给原版 {@code PackRepository} 补的成员。
     * 本仓的编译视图里没有这一条，所以直接写它的私有 {@code field_14227}（{@code Set<RepositorySource>}）——
     * 语义与上游相同：把这份 source 加进仓库的源集合，下次 reload 时它才会被枚举。
     */
    private static void addSource(class_3283 resourcePacks, class_3285 source) {
        try {
            java.lang.reflect.Field sourcesField = class_3283.class.getDeclaredField("field_14227");
            sourcesField.setAccessible(true);
            Object sources = sourcesField.get(resourcePacks);
            if (!(sources instanceof java.util.Set<?> sourceSet)) {
                throw new IllegalStateException("PackRepository.field_14227 不是集合：" + sources);
            }
            ((java.util.Set<class_3285>) sourceSet).add(source);
        } catch (NoSuchFieldException | IllegalAccessException inaccessible) {
            throw new IllegalStateException("PackRepository 没有可写的源集合（addPackFinder 未承载）", inaccessible);
        }
    }

    @NotNull
    public static PathPackResources createPackForMod(final IModFileInfo mf) {
        return new PathPackResources(mf.getFile().getFileName(), true, mf.getFile().getFilePath()){
            private final IModFile modFile = mf.getFile();

            @Override
            @NotNull
            protected Path resolve(String ... paths) {
                return this.modFile.findResource(paths);
            }
        };
    }

    public static List<String> getPackNames() {
        return ModList.get().applyForEachModFile(mf -> "mod:" + ((IModInfo)mf.getModInfos().get(0)).getModId()).filter(n -> !n.equals("mod:minecraft")).collect(Collectors.toList());
    }

    public static <V> Comparator<Map.Entry<String, V>> getSorter() {
        ArrayList<String> order = new ArrayList<String>();
        order.add("vanilla");
        order.add("mod_resources");
        ModList.get().getModFiles().stream().filter(mf -> mf.requiredLanguageLoaders().stream().map(spec -> ((IModFileInfo.LanguageSpec) spec).languageName()).noneMatch("minecraft"::equals)).map(e -> ((IModInfo)e.getMods().get(0)).getModId()).map(e -> "mod:" + e).forEach(order::add);
        Object2IntOpenHashMap order_f = new Object2IntOpenHashMap(order.size());
        for (int x = 0; x < order.size(); ++x) {
            order_f.put((Object)((String)order.get(x)), x);
        }
        return (arg_0, arg_1) -> ResourcePackLoader.lambda$getSorter$14((Object2IntMap)order_f, arg_0, arg_1);
    }

    private static /* synthetic */ int lambda$getSorter$14(Object2IntMap order_f, Map.Entry e1, Map.Entry e2) {
        int i2;
        String s1 = (String)e1.getKey();
        String s2 = (String)e2.getKey();
        int i1 = order_f.getOrDefault((Object)s1, -1);
        if (i1 == (i2 = order_f.getOrDefault((Object)s2, -1)) && i1 == -1) {
            return s1.compareTo(s2);
        }
        if (i1 == -1) {
            return 1;
        }
        if (i2 == -1) {
            return -1;
        }
        return i2 - i1;
    }
    // region forge1211gen2 net/minecraftforge/resource/ResourcePackLoader
    public  static void loadResourcePacks(net.minecraft.class_3283 a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.resource.ResourcePackLoader#loadResourcePacks(Lnet/minecraft/class_3283;Z)V");
    }
    // endregion forge1211gen2
}
