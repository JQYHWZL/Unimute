// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/CommandEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import com.mojang.brigadier.ParseResults;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class CommandEvent extends Event implements ICancellableEvent {
    private ParseResults<net.minecraft.class_2168> parse;
    
    private Throwable exception;

    public CommandEvent(ParseResults<net.minecraft.class_2168> parse) {
        this.parse = parse;
    }

    
    public ParseResults<net.minecraft.class_2168> getParseResults() {
        return this.parse;
    }

    public void setParseResults(ParseResults<net.minecraft.class_2168> parse) {
        this.parse = parse;
    }

    
    
    public Throwable getException() {
        return this.exception;
    }

    public void setException( Throwable exception) {
        this.exception = exception;
    }
}
