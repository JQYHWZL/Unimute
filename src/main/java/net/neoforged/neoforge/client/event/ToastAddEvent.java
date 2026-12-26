// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ToastAddEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ToastAddEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_368 toast;

    public ToastAddEvent(net.minecraft.class_368 toast) {
        this.toast = toast;
    }

    public net.minecraft.class_368 getToast() {
        return toast;
    }
}
