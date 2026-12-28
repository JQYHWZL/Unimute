// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.event.level;

import net.minecraft.class_1936;
import net.minecraft.class_2338;
import net.minecraft.class_2680;

public abstract class BlockEvent extends net.minecraftforge.eventbus.api.Event {

    public BlockEvent() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent 构造，语义未实现");
    }
    public net.minecraft.class_1936 getLevel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent#getLevel，语义未实现");
    }
    public net.minecraft.class_2338 getPos() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent#getPos，语义未实现");
    }
    public net.minecraft.class_2680 getState() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent#getState，语义未实现");
    }
    public static class BlockToolModificationEvent extends net.minecraftforge.event.level.BlockEvent {
        public net.minecraft.class_1657 getPlayer() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#getPlayer，语义未实现");
        }
        public net.minecraft.class_1799 getHeldItemStack() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#getHeldItemStack，语义未实现");
        }
        public net.minecraftforge.common.ToolAction getToolAction() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#getToolAction，语义未实现");
        }
        public boolean isSimulated() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#isSimulated，语义未实现");
        }
        public net.minecraft.class_1838 getContext() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#getContext，语义未实现");
        }
        public void setFinalState(net.minecraft.class_2680 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#setFinalState，语义未实现");
        }
        public net.minecraft.class_2680 getFinalState() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BlockToolModificationEvent#getFinalState，语义未实现");
        }
    }
    public static class BreakEvent extends net.minecraftforge.event.level.BlockEvent {
        public net.minecraft.class_1657 getPlayer() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BreakEvent#getPlayer，语义未实现");
        }
        public int getExpToDrop() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BreakEvent#getExpToDrop，语义未实现");
        }
        public void setExpToDrop(int a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$BreakEvent#setExpToDrop，语义未实现");
        }
    }
    public static class CreateFluidSourceEvent extends net.minecraftforge.eventbus.api.Event {
        public net.minecraft.class_1937 getLevel() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$CreateFluidSourceEvent#getLevel，语义未实现");
        }
        public net.minecraft.class_2338 getPos() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$CreateFluidSourceEvent#getPos，语义未实现");
        }
        public net.minecraft.class_2680 getState() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$CreateFluidSourceEvent#getState，语义未实现");
        }
    }
    public static class CropGrowEvent extends net.minecraftforge.event.level.BlockEvent {

    }
    public static class EntityMultiPlaceEvent extends net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent {
        public java.util.List<net.minecraftforge.common.util.BlockSnapshot> getReplacedBlockSnapshots() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$EntityMultiPlaceEvent#getReplacedBlockSnapshots，语义未实现");
        }
    }
    public static class EntityPlaceEvent extends net.minecraftforge.event.level.BlockEvent {
        public net.minecraft.class_1297 getEntity() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$EntityPlaceEvent#getEntity，语义未实现");
        }
        public net.minecraftforge.common.util.BlockSnapshot getBlockSnapshot() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$EntityPlaceEvent#getBlockSnapshot，语义未实现");
        }
        public net.minecraft.class_2680 getPlacedBlock() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$EntityPlaceEvent#getPlacedBlock，语义未实现");
        }
        public net.minecraft.class_2680 getPlacedAgainst() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$EntityPlaceEvent#getPlacedAgainst，语义未实现");
        }
    }
    public static class FarmlandTrampleEvent extends net.minecraftforge.event.level.BlockEvent {
        public net.minecraft.class_1297 getEntity() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$FarmlandTrampleEvent#getEntity，语义未实现");
        }
        public float getFallDistance() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$FarmlandTrampleEvent#getFallDistance，语义未实现");
        }
    }
    public static class FluidPlaceBlockEvent extends net.minecraftforge.event.level.BlockEvent {
        public net.minecraft.class_2338 getLiquidPos() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$FluidPlaceBlockEvent#getLiquidPos，语义未实现");
        }
        public net.minecraft.class_2680 getNewState() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$FluidPlaceBlockEvent#getNewState，语义未实现");
        }
        public void setNewState(net.minecraft.class_2680 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$FluidPlaceBlockEvent#setNewState，语义未实现");
        }
        public net.minecraft.class_2680 getOriginalState() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$FluidPlaceBlockEvent#getOriginalState，语义未实现");
        }
    }
    public static class NeighborNotifyEvent extends net.minecraftforge.event.level.BlockEvent {
        public java.util.EnumSet<net.minecraft.class_2350> getNotifiedSides() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$NeighborNotifyEvent#getNotifiedSides，语义未实现");
        }
        public boolean getForceRedstoneUpdate() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$NeighborNotifyEvent#getForceRedstoneUpdate，语义未实现");
        }
    }
    public static class PortalSpawnEvent extends net.minecraftforge.event.level.BlockEvent {
        public net.minecraft.class_2424 getPortalSize() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.BlockEvent$PortalSpawnEvent#getPortalSize，语义未实现");
        }
    }
}
