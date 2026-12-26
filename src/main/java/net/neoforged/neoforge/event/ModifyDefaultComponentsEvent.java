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

    
    public void modify(net.minecraft.class_1935 item, Consumer<net.minecraft.class_9326.class_9327> patch) {
        var builder = net.minecraft.class_9326.method_57841();
        patch.accept(builder);
        var compPatch = builder.method_57852();
        if (!compPatch.method_57848()) {
            throw new UnsupportedOperationException(
                    "SHIM_MEMBER_UNIMPLEMENTED: modifyDefaultComponentsFrom is not available in the 1.21.1 view");
        }
    }

    
    public void modifyMatching(java.util.function.Predicate<? super net.minecraft.class_1792> predicate, Consumer<net.minecraft.class_9326.class_9327> patch) {
        getAllItems().filter(predicate).forEach(item -> modify(item, patch));
    }

    
    public Stream<net.minecraft.class_1792> getAllItems() {
        return net.minecraft.class_7923.field_41178.method_10220();
    }
}
