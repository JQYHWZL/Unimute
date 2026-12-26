// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/UseItemOnBlockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import com.google.common.base.Preconditions;
public class UseItemOnBlockEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1937 level;
    
    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_1268 hand;
    private final net.minecraft.class_1799 heldItem;
    private final net.minecraft.class_2338 pos;
    
    private final net.minecraft.class_2350 face;
    private final net.minecraft.class_1838 context;
    private final UsePhase usePhase;
    private net.minecraft.class_9062 cancellationResult = net.minecraft.class_9062.field_47731;

    public UseItemOnBlockEvent(net.minecraft.class_1838 context, UsePhase usePhase) {
        super();
        this.level = Preconditions.checkNotNull(context.method_8045(), "Null level in UseItemOnBlockEvent!");
        this.player = context.method_8036();
        this.heldItem = Preconditions.checkNotNull(context.method_8041(), "Null heldItem in UseItemOnBlockEvent!");
        this.hand = Preconditions.checkNotNull(context.method_20287(), "Null hand in UseItemOnBlockEvent!");
        this.pos = Preconditions.checkNotNull(context.method_8037(), "Null position in UseItemOnBlockEvent!");
        this.face = context.method_8038();
        this.context = context;
        this.usePhase = usePhase;
    }

    
    
    public net.minecraft.class_1657 getPlayer() {
        return player;
    }

    
    public net.minecraft.class_1268 getHand() {
        return hand;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return heldItem;
    }

    
    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    
    
    public net.minecraft.class_2350 getFace() {
        return face;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    
    public net.minecraft.class_1838 getUseOnContext() {
        return this.context;
    }

    
    public UsePhase getUsePhase() {
        return this.usePhase;
    }

    
    public LogicalSide getSide() {
        return getLevel().field_9236 ? LogicalSide.CLIENT : LogicalSide.SERVER;
    }

    
    public void cancelWithResult(net.minecraft.class_9062 result) {
        this.setCancellationResult(result);
        this.setCanceled(true);
    }

    
    public net.minecraft.class_9062 getCancellationResult() {
        return cancellationResult;
    }

    
    public void setCancellationResult(net.minecraft.class_9062 result) {
        this.cancellationResult = result;
    }

    public enum UsePhase {
        
        ITEM_BEFORE_BLOCK,

        
        BLOCK,

        
        ITEM_AFTER_BLOCK
    }
}
