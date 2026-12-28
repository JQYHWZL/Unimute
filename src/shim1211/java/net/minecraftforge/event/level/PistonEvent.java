// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.event.level;

import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_2674;

public abstract class PistonEvent extends net.minecraftforge.event.level.BlockEvent {

    public PistonEvent() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent 构造，语义未实现");
    }
    public net.minecraft.class_2350 getDirection() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent#getDirection，语义未实现");
    }
    public net.minecraft.class_2338 getFaceOffsetPos() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent#getFaceOffsetPos，语义未实现");
    }
    public net.minecraftforge.event.level.PistonEvent.PistonMoveType getPistonMoveType() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent#getPistonMoveType，语义未实现");
    }
    public net.minecraft.class_2674 getStructureHelper() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent#getStructureHelper，语义未实现");
    }
    public static class PistonMoveType extends java.lang.Enum<net.minecraftforge.event.level.PistonEvent.PistonMoveType> {
        public net.minecraftforge.event.level.PistonEvent.PistonMoveType[] values() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent$PistonMoveType#values，语义未实现");
        }
        public net.minecraftforge.event.level.PistonEvent.PistonMoveType valueOf(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.PistonEvent$PistonMoveType#valueOf，语义未实现");
        }
    }
    public static class Post extends net.minecraftforge.event.level.PistonEvent {

    }
    public static class Pre extends net.minecraftforge.event.level.PistonEvent {

    }
}
