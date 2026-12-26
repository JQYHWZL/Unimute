// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterItemDecorationsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.IItemDecorator;
public class RegisterItemDecorationsEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_1792, List<IItemDecorator>> decorators;

    
    public RegisterItemDecorationsEvent(Map<net.minecraft.class_1792, List<IItemDecorator>> decorators) {
        this.decorators = decorators;
    }

    
    public void register(net.minecraft.class_1935 itemLike, IItemDecorator decorator) {
        List<IItemDecorator> itemDecoratorList = decorators.computeIfAbsent(itemLike.method_8389(), item -> new ArrayList<>());
        itemDecoratorList.add(decorator);
    }
}
