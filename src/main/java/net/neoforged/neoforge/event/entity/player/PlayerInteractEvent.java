// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerInteractEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import com.google.common.base.Preconditions;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
public abstract class PlayerInteractEvent extends PlayerEvent {
    private final net.minecraft.class_1268 hand;
    private final net.minecraft.class_2338 pos;
    
    private final net.minecraft.class_2350 face;

    protected PlayerInteractEvent(net.minecraft.class_1657 player, net.minecraft.class_1268 hand, net.minecraft.class_2338 pos,  net.minecraft.class_2350 face) {
        super(Preconditions.checkNotNull(player, "Null player in PlayerInteractEvent!"));
        this.hand = Preconditions.checkNotNull(hand, "Null hand in PlayerInteractEvent!");
        this.pos = Preconditions.checkNotNull(pos, "Null position in PlayerInteractEvent!");
        this.face = face;
    }

    
    public static class EntityInteractSpecific extends PlayerInteractEvent implements ICancellableEvent {
        private net.minecraft.class_1269 cancellationResult = net.minecraft.class_1269.field_5811;

        private final net.minecraft.class_243 localPos;
        private final net.minecraft.class_1297 target;

        public EntityInteractSpecific(net.minecraft.class_1657 player, net.minecraft.class_1268 hand, net.minecraft.class_1297 target, net.minecraft.class_243 localPos) {
            super(player, hand, target.method_24515(), null);
            this.localPos = localPos;
            this.target = target;
        }

        
        public net.minecraft.class_243 getLocalPos() {
            return localPos;
        }

        public net.minecraft.class_1297 getTarget() {
            return target;
        }

        
        public net.minecraft.class_1269 getCancellationResult() {
            return cancellationResult;
        }

        
        public void setCancellationResult(net.minecraft.class_1269 result) {
            this.cancellationResult = result;
        }
    }

    
    public static class EntityInteract extends PlayerInteractEvent implements ICancellableEvent {
        private net.minecraft.class_1269 cancellationResult = net.minecraft.class_1269.field_5811;

        private final net.minecraft.class_1297 target;

        public EntityInteract(net.minecraft.class_1657 player, net.minecraft.class_1268 hand, net.minecraft.class_1297 target) {
            super(player, hand, target.method_24515(), null);
            this.target = target;
        }

        public net.minecraft.class_1297 getTarget() {
            return target;
        }

        
        public net.minecraft.class_1269 getCancellationResult() {
            return cancellationResult;
        }

        
        public void setCancellationResult(net.minecraft.class_1269 result) {
            this.cancellationResult = result;
        }
    }

    
    public static class RightClickBlock extends PlayerInteractEvent implements ICancellableEvent {
        private net.minecraft.class_1269 cancellationResult = net.minecraft.class_1269.field_5811;

        private TriState useBlock = TriState.DEFAULT;
        private TriState useItem = TriState.DEFAULT;
        private net.minecraft.class_3965 hitVec;

        public RightClickBlock(net.minecraft.class_1657 player, net.minecraft.class_1268 hand, net.minecraft.class_2338 pos, net.minecraft.class_3965 hitVec) {
            super(player, hand, pos, hitVec.method_17780());
            this.hitVec = hitVec;
        }

        
        public TriState getUseBlock() {
            return useBlock;
        }

        
        public TriState getUseItem() {
            return useItem;
        }

        
        public net.minecraft.class_3965 getHitVec() {
            return hitVec;
        }

        
        public void setUseBlock(TriState triggerBlock) {
            this.useBlock = triggerBlock;
        }

        
        public void setUseItem(TriState triggerItem) {
            this.useItem = triggerItem;
        }

        @Override
        public void setCanceled(boolean canceled) {
            super.setCanceled(canceled);
            if (canceled) {
                useBlock = TriState.FALSE;
                useItem = TriState.FALSE;
            }
        }

        
        public net.minecraft.class_1269 getCancellationResult() {
            return cancellationResult;
        }

        
        public void setCancellationResult(net.minecraft.class_1269 result) {
            this.cancellationResult = result;
        }
    }

    
    public static class RightClickItem extends PlayerInteractEvent implements ICancellableEvent {
        private net.minecraft.class_1269 cancellationResult = net.minecraft.class_1269.field_5811;

        public RightClickItem(net.minecraft.class_1657 player, net.minecraft.class_1268 hand) {
            super(player, hand, player.method_24515(), null);
        }

        
        public net.minecraft.class_1269 getCancellationResult() {
            return cancellationResult;
        }

        
        public void setCancellationResult(net.minecraft.class_1269 result) {
            this.cancellationResult = result;
        }
    }

    
    public static class RightClickEmpty extends PlayerInteractEvent {
        public RightClickEmpty(net.minecraft.class_1657 player, net.minecraft.class_1268 hand) {
            super(player, hand, player.method_24515(), null);
        }
    }

    
    public static class LeftClickBlock extends PlayerInteractEvent implements ICancellableEvent {
        private TriState useBlock = TriState.DEFAULT;
        private TriState useItem = TriState.DEFAULT;
        private final Action action;

        
        public LeftClickBlock(net.minecraft.class_1657 player, net.minecraft.class_2338 pos, net.minecraft.class_2350 face, Action action) {
            super(player, net.minecraft.class_1268.field_5808, pos, face);
            this.action = action;
        }

        
        public TriState getUseBlock() {
            return useBlock;
        }

        
        public TriState getUseItem() {
            return useItem;
        }

        
        public Action getAction() {
            return this.action;
        }

        public void setUseBlock(TriState triggerBlock) {
            this.useBlock = triggerBlock;
        }

        public void setUseItem(TriState triggerItem) {
            this.useItem = triggerItem;
        }

        @Override
        public void setCanceled(boolean canceled) {
            super.setCanceled(canceled);
            if (canceled) {
                useBlock = TriState.FALSE;
                useItem = TriState.FALSE;
            }
        }

        public enum Action {
            
            START,
            
            STOP,
            
            ABORT,
            
            CLIENT_HOLD;

            public static Action convert(net.minecraft.class_2846.class_2847 action) {
                return switch (action) {
                    default -> START;
                    case field_12968 -> START;
                    case field_12973 -> STOP;
                    case field_12971 -> ABORT;
                };
            }
        }
    }

    
    public static class LeftClickEmpty extends PlayerInteractEvent {
        public LeftClickEmpty(net.minecraft.class_1657 player) {
            super(player, net.minecraft.class_1268.field_5808, player.method_24515(), null);
        }
    }

    
    public net.minecraft.class_1268 getHand() {
        return hand;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return getEntity().method_5998(hand);
    }

    
    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    
    
    public net.minecraft.class_2350 getFace() {
        return face;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return getEntity().method_37908();
    }

    
    public LogicalSide getSide() {
        return getLevel().field_9236 ? LogicalSide.CLIENT : LogicalSide.SERVER;
    }
}
