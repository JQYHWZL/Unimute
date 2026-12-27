package net.minecraftforge.fml;

import com.google.common.graph.GraphBuilder;
import com.google.common.graph.MutableGraph;
import cpw.mods.modlauncher.util.ServiceLoaderUtils;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.toposort.TopologicalSort;

/**
 * 加载阶段机（对标 {@code net.minecraftforge:fmlcore:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>上游构造器从 {@code FMLLoader.getGameLayer()} 的 {@link ServiceLoader} 收 {@link IModStateProvider}
 * 并按其阶段建表；{@link #getStates(ModLoadingPhase)} 用前驱关系建图后拓扑排序，
 * {@link #findState(String)} 按名找、找不到抛 {@link IllegalArgumentException}。
 */
public class ModStateManager {
    static ModStateManager INSTANCE;
    private final EnumMap<ModLoadingPhase, List<IModLoadingState>> stateMap;

    public ModStateManager() {
        INSTANCE = this;
        ServiceLoader<IModStateProvider> sp = ServiceLoader.load(FMLLoader.getGameLayer(), IModStateProvider.class);
        EnumMap<ModLoadingPhase, List<IModLoadingState>> byPhase = new EnumMap<>(ModLoadingPhase.class);
        ServiceLoaderUtils.streamWithErrorHandling(sp, sce -> {
        }).map(provider -> (java.util.List<IModLoadingState>) provider.getAllStates())
                .flatMap(Collection::stream)
                .forEach(state -> byPhase.computeIfAbsent(state.phase(), p -> new java.util.ArrayList<>())
                        .add(state));
        this.stateMap = byPhase;
    }

    public List<IModLoadingState> getStates(ModLoadingPhase phase) {
        List<IModLoadingState> nodes = this.stateMap.get(phase);
        Map<String, IModLoadingState> lookup = nodes.stream()
                .collect(Collectors.toMap(IModLoadingState::name, Function.identity()));
        MutableGraph<IModLoadingState> graph = GraphBuilder.directed().allowsSelfLoops(false).build();
        ModLoadingState dummy = ModLoadingState.empty("", "", phase);
        nodes.forEach(graph::addNode);
        graph.addNode(dummy);
        nodes.forEach(n -> graph.putEdge(lookup.getOrDefault(n.previous(), dummy), n));
        return TopologicalSort.topologicalSort(graph, Comparator.comparingInt(nodes::indexOf)).stream()
                .filter(st -> st != dummy)
                .collect(Collectors.toList());
    }

    public IModLoadingState findState(String stateName) {
        return this.stateMap.values().stream()
                .flatMap(Collection::stream)
                .filter(mls -> mls.name().equals(stateName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown IModLoadingState: " + stateName));
    }
}
