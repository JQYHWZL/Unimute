// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/UseItemOnBlockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.extensions.IItemExtension;
public class UseItemOnBlockEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1937 level;
    
    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_1268 hand;
    private final net.minecraft.class_1799 heldItem;
    private final net.minecraft.class_2338 pos;
    
    private final net.minecraft.class_2350 face;
    private final net.minecraft.class_1838 context;
    private final UsePhase usePhase;
    private ItemInteractionResult cancellationResult = ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

    public UseItemOnBlockEvent(net.minecraft.class_1838 context, UsePhase usePhase) {
        super();
        this.level = Preconditions.checkNotNull(context.getLevel(), "Null level in UseItemOnBlockEvent!");
        this.player = context.getPlayer();
        this.heldItem = Preconditions.checkNotNull(context.getItemInHand(), "Null heldItem in UseItemOnBlockEvent!");
        this.hand = Preconditions.checkNotNull(context.getHand(), "Null hand in UseItemOnBlockEvent!");
        this.pos = Preconditions.checkNotNull(context.getClickedPos(), "Null position in UseItemOnBlockEvent!");
        this.face = context.getClickedFace();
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
        return getLevel().isClientSide ? LogicalSide.CLIENT : LogicalSide.SERVER;
    }

    
    public void cancelWithResult(ItemInteractionResult result) {
        this.setCancellationResult(result);
        this.setCanceled(true);
    }

    
    public ItemInteractionResult getCancellationResult() {
        return cancellationResult;
    }

    
    public void setCancellationResult(ItemInteractionResult result) {
        this.cancellationResult = result;
    }

    public enum UsePhase {
        
        ITEM_BEFORE_BLOCK,

        
        BLOCK,

        
        ITEM_AFTER_BLOCK
    }
}
