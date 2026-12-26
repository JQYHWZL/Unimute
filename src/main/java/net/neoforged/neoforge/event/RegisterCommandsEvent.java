// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/RegisterCommandsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import com.mojang.brigadier.CommandDispatcher;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public class RegisterCommandsEvent extends Event {
    private final CommandDispatcher<net.minecraft.class_2168> dispatcher;
    private final net.minecraft.class_2170.class_5364 environment;
    private final net.minecraft.class_7157 context;

    public RegisterCommandsEvent(CommandDispatcher<net.minecraft.class_2168> dispatcher, net.minecraft.class_2170.class_5364 environment, net.minecraft.class_7157 context) {
        this.dispatcher = dispatcher;
        this.environment = environment;
        this.context = context;
    }

    
    public CommandDispatcher<net.minecraft.class_2168> getDispatcher() {
        return dispatcher;
    }

    
    public net.minecraft.class_2170.class_5364 getCommandSelection() {
        return environment;
    }

    
    public net.minecraft.class_7157 getBuildContext() {
        return context;
    }
}
