// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/BlockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import com.google.common.collect.ImmutableList;
import java.util.EnumSet;
import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.util.BlockSnapshot;
public abstract class BlockEvent extends Event {
    private static final boolean DEBUG = Boolean.parseBoolean(System.getProperty("neoforge.debugBlockEvent", "false"));

    private final net.minecraft.class_1936 level;
    private final net.minecraft.class_2338 pos;
    private final net.minecraft.class_2680 state;

    public BlockEvent(net.minecraft.class_1936 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state) {
        this.pos = pos;
        this.level = level;
        this.state = state;
    }

    public net.minecraft.class_1936 getLevel() {
        return level;
    }

    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    public net.minecraft.class_2680 getState() {
        return state;
    }

    
    public static class BreakEvent extends BlockEvent implements ICancellableEvent {
        private final net.minecraft.class_1657 player;

        public BreakEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, net.minecraft.class_1657 player) {
            super(level, pos, state);
            this.player = player;
        }

        
        public net.minecraft.class_1657 getPlayer() {
            return player;
        }
    }

    
    public static class EntityPlaceEvent extends BlockEvent implements ICancellableEvent {
        private final net.minecraft.class_1297 entity;
        private final BlockSnapshot blockSnapshot;
        private final net.minecraft.class_2680 placedBlock;
        private final net.minecraft.class_2680 placedAgainst;

        public EntityPlaceEvent(BlockSnapshot blockSnapshot, net.minecraft.class_2680 placedAgainst,  net.minecraft.class_1297 entity) {
            super(blockSnapshot.getLevel(), blockSnapshot.getPos(), !(entity instanceof net.minecraft.class_1657) ? blockSnapshot.getState() : blockSnapshot.getCurrentState());
            this.entity = entity;
            this.blockSnapshot = blockSnapshot;
            this.placedBlock = !(entity instanceof net.minecraft.class_1657) ? blockSnapshot.getState() : blockSnapshot.getCurrentState();
            this.placedAgainst = placedAgainst;

            if (DEBUG) {
                System.out.printf("Created EntityPlaceEvent - [PlacedBlock: %s ][PlacedAgainst: %s ][net.minecraft.class_1297: %s ]\n", getPlacedBlock(), placedAgainst, entity);
            }
        }

        
        public net.minecraft.class_1297 getEntity() {
            return entity;
        }

        public BlockSnapshot getBlockSnapshot() {
            return blockSnapshot;
        }

        public net.minecraft.class_2680 getPlacedBlock() {
            return placedBlock;
        }

        public net.minecraft.class_2680 getPlacedAgainst() {
            return placedAgainst;
        }
    }

    
    public static class EntityMultiPlaceEvent extends EntityPlaceEvent implements ICancellableEvent {
        private final List<BlockSnapshot> blockSnapshots;

        public EntityMultiPlaceEvent(List<BlockSnapshot> blockSnapshots, net.minecraft.class_2680 placedAgainst,  net.minecraft.class_1297 entity) {
            super(blockSnapshots.get(0), placedAgainst, entity);
            this.blockSnapshots = ImmutableList.copyOf(blockSnapshots);
            if (DEBUG) {
                System.out.printf("Created EntityMultiPlaceEvent - [PlacedAgainst: %s ][net.minecraft.class_1297: %s ]\n", placedAgainst, entity);
            }
        }

        
        public List<BlockSnapshot> getReplacedBlockSnapshots() {
            return blockSnapshots;
        }
    }

    
    public static class NeighborNotifyEvent extends BlockEvent implements ICancellableEvent {
        private final EnumSet<net.minecraft.class_2350> notifiedSides;
        private final boolean forceRedstoneUpdate;

        public NeighborNotifyEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, EnumSet<net.minecraft.class_2350> notifiedSides, boolean forceRedstoneUpdate) {
            super(level, pos, state);
            this.notifiedSides = notifiedSides;
            this.forceRedstoneUpdate = forceRedstoneUpdate;
        }

        
        public EnumSet<net.minecraft.class_2350> getNotifiedSides() {
            return notifiedSides;
        }

        
        public boolean getForceRedstoneUpdate() {
            return forceRedstoneUpdate;
        }
    }

    
    public static class FluidPlaceBlockEvent extends BlockEvent implements ICancellableEvent {
        private final net.minecraft.class_2338 liquidPos;
        private net.minecraft.class_2680 newState;
        private net.minecraft.class_2680 origState;

        public FluidPlaceBlockEvent(net.minecraft.class_1936 level, net.minecraft.class_2338 pos, net.minecraft.class_2338 liquidPos, net.minecraft.class_2680 state) {
            super(level, pos, state);
            this.liquidPos = liquidPos;
            this.newState = state;
            this.origState = level.method_8320(pos);
        }

        
        public net.minecraft.class_2338 getLiquidPos() {
            return liquidPos;
        }

        
        public net.minecraft.class_2680 getNewState() {
            return newState;
        }

        public void setNewState(net.minecraft.class_2680 state) {
            this.newState = state;
        }

        
        public net.minecraft.class_2680 getOriginalState() {
            return origState;
        }
    }

    
    public static class FarmlandTrampleEvent extends BlockEvent implements ICancellableEvent {
        private final net.minecraft.class_1297 entity;
        private final float fallDistance;

        public FarmlandTrampleEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, float fallDistance, net.minecraft.class_1297 entity) {
            super(level, pos, state);
            this.entity = entity;
            this.fallDistance = fallDistance;
        }

        public net.minecraft.class_1297 getEntity() {
            return entity;
        }

        public float getFallDistance() {
            return fallDistance;
        }
    }

    
    public static class PortalSpawnEvent extends BlockEvent implements ICancellableEvent {
        private final net.minecraft.class_2424 size;

        public PortalSpawnEvent(net.minecraft.class_1936 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, net.minecraft.class_2424 size) {
            super(level, pos, state);
            this.size = size;
        }

        public net.minecraft.class_2424 getPortalSize() {
            return size;
        }
    }

    
    public static class BlockToolModificationEvent extends BlockEvent implements ICancellableEvent {
        private final net.minecraft.class_1838 context;
        private final ItemAbility itemAbility;
        private final boolean simulate;
        private net.minecraft.class_2680 state;

        public BlockToolModificationEvent(net.minecraft.class_2680 originalState, net.minecraft.class_1838 context, ItemAbility itemAbility, boolean simulate) {
            super(context.method_8045(), context.method_8037(), originalState);
            this.context = context;
            this.state = originalState;
            this.itemAbility = itemAbility;
            this.simulate = simulate;
        }

        
        
        public net.minecraft.class_1657 getPlayer() {
            return this.context.method_8036();
        }

        
        public net.minecraft.class_1799 getHeldItemStack() {
            return this.context.method_8041();
        }

        
        public ItemAbility getItemAbility() {
            return this.itemAbility;
        }

        
        public boolean isSimulated() {
            return this.simulate;
        }

        
        public net.minecraft.class_1838 getContext() {
            return context;
        }

        
        public void setFinalState( net.minecraft.class_2680 finalState) {
            this.state = finalState;
        }

        
        public net.minecraft.class_2680 getFinalState() {
            return state;
        }
    }
}
