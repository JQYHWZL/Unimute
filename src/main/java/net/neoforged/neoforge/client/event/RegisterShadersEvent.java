// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterShadersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterShadersEvent extends Event implements IModBusEvent {
    private final net.minecraft.class_5912 resourceProvider;
    private final List<Pair<net.minecraft.class_5944, Consumer<net.minecraft.class_5944>>> shaderList;

    
    public RegisterShadersEvent(net.minecraft.class_5912 resourceProvider, List<Pair<net.minecraft.class_5944, Consumer<net.minecraft.class_5944>>> shaderList) {
        this.resourceProvider = resourceProvider;
        this.shaderList = shaderList;
    }

    
    public net.minecraft.class_5912 getResourceProvider() {
        return resourceProvider;
    }

    
    public void registerShader(net.minecraft.class_5944 shaderInstance, Consumer<net.minecraft.class_5944> onLoaded) {
        shaderList.add(Pair.of(shaderInstance, onLoaded));
    }
}
