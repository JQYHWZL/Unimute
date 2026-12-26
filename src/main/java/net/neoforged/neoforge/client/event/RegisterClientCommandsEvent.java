// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterClientCommandsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.mojang.brigadier.CommandDispatcher;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
public class RegisterClientCommandsEvent extends Event {
    private final CommandDispatcher<net.minecraft.class_2168> dispatcher;
    private final net.minecraft.class_7157 context;

    
    public RegisterClientCommandsEvent(CommandDispatcher<net.minecraft.class_2168> dispatcher, net.minecraft.class_7157 context) {
        this.dispatcher = dispatcher;
        this.context = context;
    }

    
    public CommandDispatcher<net.minecraft.class_2168> getDispatcher() {
        return dispatcher;
    }

    
    public net.minecraft.class_7157 getBuildContext() {
        return context;
    }
}
