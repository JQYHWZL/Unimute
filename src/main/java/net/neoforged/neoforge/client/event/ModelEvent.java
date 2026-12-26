// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ModelEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.base.Preconditions;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
public abstract class ModelEvent extends Event {
    
    protected ModelEvent() {}

    
    public static class ModifyBakingResult extends ModelEvent implements IModBusEvent {
        private final Map<net.minecraft.class_1091, net.minecraft.class_1087> models;
        private final Function<net.minecraft.class_4730, net.minecraft.class_1058> textureGetter;
        private final net.minecraft.class_1088 modelBakery;

        
        public ModifyBakingResult(Map<net.minecraft.class_1091, net.minecraft.class_1087> models, Function<net.minecraft.class_4730, net.minecraft.class_1058> textureGetter, net.minecraft.class_1088 modelBakery) {
            this.models = models;
            this.textureGetter = textureGetter;
            this.modelBakery = modelBakery;
        }

        
        public Map<net.minecraft.class_1091, net.minecraft.class_1087> getModels() {
            return models;
        }

        
        public Function<net.minecraft.class_4730, net.minecraft.class_1058> getTextureGetter() {
            return textureGetter;
        }

        
        public net.minecraft.class_1088 getModelBakery() {
            return modelBakery;
        }
    }

    
    public static class BakingCompleted extends ModelEvent implements IModBusEvent {
        private final net.minecraft.class_1092 modelManager;
        private final Map<net.minecraft.class_1091, net.minecraft.class_1087> models;
        private final net.minecraft.class_1088 modelBakery;

        
        public BakingCompleted(net.minecraft.class_1092 modelManager, Map<net.minecraft.class_1091, net.minecraft.class_1087> models, net.minecraft.class_1088 modelBakery) {
            this.modelManager = modelManager;
            this.models = models;
            this.modelBakery = modelBakery;
        }

        
        public net.minecraft.class_1092 getModelManager() {
            return modelManager;
        }

        
        public Map<net.minecraft.class_1091, net.minecraft.class_1087> getModels() {
            return models;
        }

        
        public net.minecraft.class_1088 getModelBakery() {
            return modelBakery;
        }
    }

    
    public static class RegisterAdditional extends ModelEvent implements IModBusEvent {
        private final Set<net.minecraft.class_1091> models;

        
        public RegisterAdditional(Set<net.minecraft.class_1091> models) {
            this.models = models;
        }

        
        public void register(net.minecraft.class_1091 model) {
            Preconditions.checkArgument(
                    model.method_4740().equals("standalone"),
                    "Side-loaded models must use the '" + "standalone" + "' variant");
            models.add(model);
        }
    }

    
    public static class RegisterGeometryLoaders extends ModelEvent implements IModBusEvent {
        private final Map<net.minecraft.class_2960, IGeometryLoader<?>> loaders;

        
        public RegisterGeometryLoaders(Map<net.minecraft.class_2960, IGeometryLoader<?>> loaders) {
            this.loaders = loaders;
        }

        
        public void register(net.minecraft.class_2960 key, IGeometryLoader<?> loader) {
            Preconditions.checkArgument(!loaders.containsKey(key), "Geometry loader already registered: " + key);
            loaders.put(key, loader);
        }
    }
}
