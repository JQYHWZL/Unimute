// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterKeyMappingsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import org.apache.commons.lang3.ArrayUtils;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterKeyMappingsEvent extends Event implements IModBusEvent {
    private final net.minecraft.class_315 options;

    
    public RegisterKeyMappingsEvent(net.minecraft.class_315 options) {
        this.options = options;
    }

    
    public void register(net.minecraft.class_304 key) {
        try {
            java.lang.reflect.Field field = net.minecraft.class_315.class.getDeclaredField("field_1839");
            field.setAccessible(true);
            field.set(options, ArrayUtils.add(options.field_1839, key));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("无法登记按键映射（field_1839 不可写）", failure);
        }
    }
}
