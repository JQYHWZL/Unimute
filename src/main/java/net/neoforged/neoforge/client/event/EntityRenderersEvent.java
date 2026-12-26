// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/EntityRenderersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.collect.ImmutableMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.ClientHooks;
public abstract class EntityRenderersEvent extends Event implements IModBusEvent {
    
    protected EntityRenderersEvent() {}

    
    public static class RegisterLayerDefinitions extends EntityRenderersEvent {
        
        public RegisterLayerDefinitions() {}

        
        public void registerLayerDefinition(net.minecraft.class_5601 layerLocation, Supplier<net.minecraft.class_5607> supplier) {
            ClientHooks.registerLayerDefinition(layerLocation, supplier);
        }
    }

    
    public static class RegisterRenderers extends EntityRenderersEvent {
        
        public RegisterRenderers() {}

        
        public <T extends net.minecraft.class_1297> void registerEntityRenderer(net.minecraft.class_1299<? extends T> entityType, net.minecraft.class_5617<T> entityRendererProvider) {
            net.minecraft.class_5619.method_32173(entityType, entityRendererProvider);
        }

        
        public <T extends net.minecraft.class_2586> void registerBlockEntityRenderer(net.minecraft.class_2591<? extends T> blockEntityType, net.minecraft.class_5614<T> blockEntityRendererProvider) {
            net.minecraft.class_5616.method_32144(blockEntityType, blockEntityRendererProvider);
        }
    }

    
    public static class AddLayers extends EntityRenderersEvent {
        private final Map<net.minecraft.class_1299<?>, net.minecraft.class_897<?>> renderers;
        private final Map<net.minecraft.class_8685.class_7920, net.minecraft.class_897<? extends net.minecraft.class_1657>> skinMap;
        private final net.minecraft.class_5617.class_5618 context;

        
        public AddLayers(Map<net.minecraft.class_1299<?>, net.minecraft.class_897<?>> renderers, Map<net.minecraft.class_8685.class_7920, net.minecraft.class_897<? extends net.minecraft.class_1657>> playerRenderers, net.minecraft.class_5617.class_5618 context) {
            this.renderers = renderers;
            this.skinMap = playerRenderers;
            this.context = context;
        }

        
        public Set<net.minecraft.class_8685.class_7920> getSkins() {
            return skinMap.keySet();
        }

        
        
        @SuppressWarnings("unchecked")
        public <R extends net.minecraft.class_897<? extends net.minecraft.class_1657>> R getSkin(net.minecraft.class_8685.class_7920 skinModel) {
            return (R) skinMap.get(skinModel);
        }

        
        public Set<net.minecraft.class_1299<?>> getEntityTypes() {
            return renderers.keySet();
        }

        
        
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.class_1297, R extends net.minecraft.class_897<T>> R getRenderer(net.minecraft.class_1299<? extends T> entityType) {
            return (R) renderers.get(entityType);
        }

        
        public net.minecraft.class_5599 getEntityModels() {
            return this.context.method_32170();
        }

        
        public net.minecraft.class_5617.class_5618 getContext() {
            return context;
        }
    }

    
    public static class CreateSkullModels extends EntityRenderersEvent {
        private final ImmutableMap.Builder<net.minecraft.class_2484.class_2485, net.minecraft.class_5598> builder;
        private final net.minecraft.class_5599 entityModelSet;

        
        public CreateSkullModels(ImmutableMap.Builder<net.minecraft.class_2484.class_2485, net.minecraft.class_5598> builder, net.minecraft.class_5599 entityModelSet) {
            this.builder = builder;
            this.entityModelSet = entityModelSet;
        }

        
        public net.minecraft.class_5599 getEntityModelSet() {
            return entityModelSet;
        }

        
        public void registerSkullModel(net.minecraft.class_2484.class_2485 type, net.minecraft.class_5598 model) {
            builder.put(type, model);
        }
    }
}
