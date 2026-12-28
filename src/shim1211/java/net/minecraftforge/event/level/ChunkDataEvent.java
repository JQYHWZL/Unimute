// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.event.level;

import net.minecraft.class_2487;

public abstract class ChunkDataEvent extends net.minecraftforge.event.level.ChunkEvent {

    public ChunkDataEvent() {

        super((net.minecraft.class_2791) null);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.ChunkDataEvent 构造，语义未实现");
    }
    public net.minecraft.class_2487 getData() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.ChunkDataEvent#getData，语义未实现");
    }
    public static class Load extends net.minecraftforge.event.level.ChunkDataEvent {
        public net.minecraft.class_2808 getStatus() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.ChunkDataEvent$Load#getStatus，语义未实现");
        }
    }
    public static class Save extends net.minecraftforge.event.level.ChunkDataEvent {

    }
}
