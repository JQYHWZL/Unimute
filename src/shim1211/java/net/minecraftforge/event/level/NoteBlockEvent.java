// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.event.level;

public abstract class NoteBlockEvent extends net.minecraftforge.event.level.BlockEvent {

    public NoteBlockEvent() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent 构造，语义未实现");
    }
    public net.minecraftforge.event.level.NoteBlockEvent.Note getNote() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent#getNote，语义未实现");
    }
    public net.minecraftforge.event.level.NoteBlockEvent.Octave getOctave() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent#getOctave，语义未实现");
    }
    public int getVanillaNoteId() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent#getVanillaNoteId，语义未实现");
    }
    public void setNote(net.minecraftforge.event.level.NoteBlockEvent.Note a0, net.minecraftforge.event.level.NoteBlockEvent.Octave a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent#setNote，语义未实现");
    }
    public static class Change extends net.minecraftforge.event.level.NoteBlockEvent {
        public net.minecraftforge.event.level.NoteBlockEvent.Note getOldNote() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Change#getOldNote，语义未实现");
        }
        public net.minecraftforge.event.level.NoteBlockEvent.Octave getOldOctave() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Change#getOldOctave，语义未实现");
        }
    }
    public static class Note extends java.lang.Enum<net.minecraftforge.event.level.NoteBlockEvent.Note> {
        public net.minecraftforge.event.level.NoteBlockEvent.Note[] values() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Note#values，语义未实现");
        }
        public net.minecraftforge.event.level.NoteBlockEvent.Note valueOf(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Note#valueOf，语义未实现");
        }
    }
    public static class Octave extends java.lang.Enum<net.minecraftforge.event.level.NoteBlockEvent.Octave> {
        public net.minecraftforge.event.level.NoteBlockEvent.Octave[] values() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Octave#values，语义未实现");
        }
        public net.minecraftforge.event.level.NoteBlockEvent.Octave valueOf(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Octave#valueOf，语义未实现");
        }
    }
    public static class Play extends net.minecraftforge.event.level.NoteBlockEvent {
        public net.minecraft.class_2766 getInstrument() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Play#getInstrument，语义未实现");
        }
        public void setInstrument(net.minecraft.class_2766 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.event.level.NoteBlockEvent$Play#setInstrument，语义未实现");
        }
    }
}
