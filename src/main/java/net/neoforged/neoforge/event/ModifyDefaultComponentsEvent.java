// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/ModifyDefaultComponentsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.IModBusEvent;
public final class ModifyDefaultComponentsEvent extends Event implements IModBusEvent {
    
    public ModifyDefaultComponentsEvent() {}

    
    public void modify(net.minecraft.class_1935 item, Consumer<DataComponentPatch.Builder> patch) {
        var builder = DataComponentPatch.builder();
        patch.accept(builder);
        var compPatch = builder.build();
        if (!compPatch.isEmpty()) {
            item.asItem().modifyDefaultComponentsFrom(builder.build());
        }
    }

    
    public void modifyMatching(Predicate<? super net.minecraft.class_1792> predicate, Consumer<DataComponentPatch.Builder> patch) {
        getAllItems().filter(predicate).forEach(item -> modify(item, patch));
    }

    
    public Stream<net.minecraft.class_1792> getAllItems() {
        return net.minecraft.class_7923.ITEM.stream();
    }
}
