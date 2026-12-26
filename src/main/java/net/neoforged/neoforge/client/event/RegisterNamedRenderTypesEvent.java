// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterNamedRenderTypesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.base.Preconditions;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.RenderTypeGroup;
public class RegisterNamedRenderTypesEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_2960, RenderTypeGroup> renderTypes;

    
    public RegisterNamedRenderTypesEvent(Map<net.minecraft.class_2960, RenderTypeGroup> renderTypes) {
        this.renderTypes = renderTypes;
    }

    
    public void register(net.minecraft.class_2960 key, net.minecraft.class_1921 blockRenderType, net.minecraft.class_1921 entityRenderType) {
        register(key, blockRenderType, entityRenderType, entityRenderType);
    }

    
    public void register(net.minecraft.class_2960 key, net.minecraft.class_1921 blockRenderType, net.minecraft.class_1921 entityRenderType, net.minecraft.class_1921 fabulousEntityRenderType) {
        Preconditions.checkArgument(!renderTypes.containsKey(key), "Render type already registered: " + key);
        Preconditions.checkArgument(blockRenderType.method_23031() == net.minecraft.class_290.field_1590, "The block render type must use the BLOCK vertex format.");
        Preconditions.checkArgument(net.minecraft.class_1921.method_22720().indexOf(blockRenderType) >= 0, "Only chunk render types can be used for block rendering. Query net.minecraft.class_1921#chunkBufferLayers() for a list.");
        Preconditions.checkArgument(entityRenderType.method_23031() == net.minecraft.class_290.field_1580, "The entity render type must use the NEW_ENTITY vertex format.");
        Preconditions.checkArgument(fabulousEntityRenderType.method_23031() == net.minecraft.class_290.field_1580, "The fabulous entity render type must use the NEW_ENTITY vertex format.");
        renderTypes.put(key, new RenderTypeGroup(blockRenderType, entityRenderType, fabulousEntityRenderType));
    }
}
