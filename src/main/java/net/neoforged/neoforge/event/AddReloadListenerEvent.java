// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/AddReloadListenerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.resource.ContextAwareReloadListener;
public class AddReloadListenerEvent extends Event {
    private final List<net.minecraft.class_3302> listeners = new ArrayList<>();
    private final net.minecraft.class_5350 serverResources;
    private final net.minecraft.class_5455 registryAccess;

    public AddReloadListenerEvent(net.minecraft.class_5350 serverResources, net.minecraft.class_5455 registryAccess) {
        this.serverResources = serverResources;
        this.registryAccess = registryAccess;
    }

    
    public void addListener(net.minecraft.class_3302 listener) {
        listeners.add(new WrappedStateAwareListener(listener));
    }

    public List<net.minecraft.class_3302> getListeners() {
        return ImmutableList.copyOf(listeners);
    }

    
    public net.minecraft.class_5350 getServerResources() {
        return serverResources;
    }

    
    public ICondition.IContext getConditionContext() {
        return serverResources.getConditionContext();
    }

    
    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }

    private static class WrappedStateAwareListener extends ContextAwareReloadListener implements net.minecraft.class_3302 {
        private final net.minecraft.class_3302 wrapped;

        private WrappedStateAwareListener(final net.minecraft.class_3302 wrapped) {
            this.wrapped = wrapped;
        }

        @Override
        public void injectContext(ICondition.IContext context, net.minecraft.class_7225.class_7874 registryLookup) {
            if (this.wrapped instanceof ContextAwareReloadListener contextAwareListener) {
                contextAwareListener.injectContext(context, registryLookup);
            }
        }

        @Override
        public CompletableFuture<Void> reload(final PreparationBarrier stage, final net.minecraft.class_3300 resourceManager, final net.minecraft.class_3695 preparationsProfiler, final net.minecraft.class_3695 reloadProfiler, final Executor backgroundExecutor, final Executor gameExecutor) {
            if (!ModLoader.hasErrors())
                return wrapped.reload(stage, resourceManager, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor);
            else
                return CompletableFuture.completedFuture(null);
        }
    }
}
