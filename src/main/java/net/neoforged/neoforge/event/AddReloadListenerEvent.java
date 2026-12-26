package net.neoforged.neoforge.event;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.bus.api.Event;

/**
 * NeoForge 1.21.1 的 {@code AddReloadListenerEvent}（{@code net/neoforged/neoforge/event/AddReloadListenerEvent.java}）。
 *
 * <p>已实现：{@link #addListener} / {@link #getListeners} / {@link #getRegistryAccess} / {@link #getServerResources}。
 * 未实现（1.21.1 的 {@code ICondition.IContext} 与 {@code ContextAwareReloadListener} 未移植）：
 * {@code getConditionContext()} 与「监听器包装成状态感知」那一层——监听器原样入表。
 */
public class AddReloadListenerEvent extends Event {
    private final List<net.minecraft.class_3302> listeners = new ArrayList<>();
    private final net.minecraft.class_5350 serverResources;
    private final net.minecraft.class_5455 registryAccess;

    public AddReloadListenerEvent(net.minecraft.class_5350 serverResources, net.minecraft.class_5455 registryAccess) {
        this.serverResources = serverResources;
        this.registryAccess = registryAccess;
    }

    public void addListener(net.minecraft.class_3302 listener) {
        listeners.add(listener);
    }

    public List<net.minecraft.class_3302> getListeners() {
        return ImmutableList.copyOf(listeners);
    }

    public net.minecraft.class_5350 getServerResources() {
        return serverResources;
    }

    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }
}
