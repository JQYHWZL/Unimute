// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterGuiLayersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.base.Preconditions;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
public class RegisterGuiLayersEvent extends Event implements IModBusEvent {
    private final List<GuiLayerManager.NamedLayer> layers;

    
    public RegisterGuiLayersEvent(List<GuiLayerManager.NamedLayer> layers) {
        this.layers = layers;
    }

    
    public void registerBelowAll(net.minecraft.class_2960 id, net.minecraft.class_9080.class_9081 layer) {
        register(Ordering.BEFORE, null, id, layer);
    }

    
    public void registerBelow(net.minecraft.class_2960 other, net.minecraft.class_2960 id, net.minecraft.class_9080.class_9081 layer) {
        register(Ordering.BEFORE, other, id, layer);
    }

    
    public void registerAbove(net.minecraft.class_2960 other, net.minecraft.class_2960 id, net.minecraft.class_9080.class_9081 layer) {
        register(Ordering.AFTER, other, id, layer);
    }

    
    public void registerAboveAll(net.minecraft.class_2960 id, net.minecraft.class_9080.class_9081 layer) {
        register(Ordering.AFTER, null, id, layer);
    }

    
    public void replaceLayer(net.minecraft.class_2960 id, net.minecraft.class_9080.class_9081 replacement) {
        wrapLayer(id, old -> replacement);
    }

    
    public void wrapLayer(net.minecraft.class_2960 id, UnaryOperator<net.minecraft.class_9080.class_9081> wrapper) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(wrapper);

        for (int i = 0; i < layers.size(); i++) {
            var layer = layers.get(i);
            if (layer.name().equals(id)) {
                var wrapped = wrapper.apply(layer.layer());
                Objects.requireNonNull(wrapped, "wrapping layer must not be null");
                layers.set(i, new GuiLayerManager.NamedLayer(id, wrapped));
                return;
            }
        }

        throw new IllegalArgumentException("Attempted to wrap layer with id '" + id + "', which does not exist!");
    }

    private void register(Ordering ordering,  net.minecraft.class_2960 other, net.minecraft.class_2960 key, net.minecraft.class_9080.class_9081 layer) {
        Objects.requireNonNull(key);
        for (var namedLayer : layers) {
            Preconditions.checkArgument(!namedLayer.name().equals(key), "Layer already registered: " + key);
        }

        int insertPosition;
        if (other == null) {
            insertPosition = ordering == Ordering.BEFORE ? 0 : layers.size();
        } else {
            var otherIndex = IntStream.range(0, layers.size())
                    .filter(i -> layers.get(i).name().equals(other))
                    .findFirst();
            if (otherIndex.isEmpty()) {
                throw new IllegalArgumentException("Attempted to order against an unregistered layer " + other + ". Only order against vanilla's and your own.");
            }

            insertPosition = otherIndex.getAsInt() + (ordering == Ordering.BEFORE ? 0 : 1);
        }

        layers.add(insertPosition, new GuiLayerManager.NamedLayer(key, layer));
    }

    private enum Ordering {
        BEFORE, AFTER
    }
}
