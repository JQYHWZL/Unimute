// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterSpriteSourceTypesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.collect.BiMap;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterSpriteSourceTypesEvent extends Event implements IModBusEvent {
    private final BiMap<net.minecraft.class_2960, net.minecraft.class_7951> types;

    @Internal
    public RegisterSpriteSourceTypesEvent(BiMap<net.minecraft.class_2960, net.minecraft.class_7951> types) {
        this.types = types;
    }

    
    @Deprecated(forRemoval = true, since = "1.21.1")
    public net.minecraft.class_7951 register(net.minecraft.class_2960 id, MapCodec<? extends net.minecraft.class_7948> codec) {
        if (this.types.containsKey(id)) {
            throw new IllegalStateException("Duplicate sprite source type registration " + id);
        }
        net.minecraft.class_7951 sourceType = new net.minecraft.class_7951(codec);
        register(id, sourceType);
        return sourceType;
    }

    
    public void register(net.minecraft.class_2960 id, net.minecraft.class_7951 sourceType) {
        if (this.types.containsKey(id)) {
            throw new IllegalStateException("Duplicate sprite source type registration " + id);
        }
        this.types.put(id, sourceType);
    }
}
