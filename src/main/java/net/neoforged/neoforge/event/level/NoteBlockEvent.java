// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/NoteBlockEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import com.google.common.base.Preconditions;

import net.neoforged.bus.api.ICancellableEvent;
public abstract class NoteBlockEvent extends BlockEvent {
    private int noteId;

    protected NoteBlockEvent(net.minecraft.class_1937 world, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, int note) {
        super(world, pos, state);
        this.noteId = note;
    }

    
    public Note getNote() {
        return Note.fromId(noteId);
    }

    
    public Octave getOctave() {
        return Octave.fromId(noteId);
    }

    
    public int getVanillaNoteId() {
        return noteId;
    }

    
    public void setNote(Note note, Octave octave) {
        Preconditions.checkArgument(octave != Octave.HIGH || note == Note.F_SHARP, "Octave.HIGH is only valid for Note.F_SHARP!");
        this.noteId = note.ordinal() + octave.ordinal() * 12;
    }

    
    public static class Play extends NoteBlockEvent implements ICancellableEvent {
        private net.minecraft.class_2766 instrument;

        public Play(net.minecraft.class_1937 world, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, int note, net.minecraft.class_2766 instrument) {
            super(world, pos, state, note);
            this.instrument = instrument;
        }

        public net.minecraft.class_2766 getInstrument() {
            return instrument;
        }

        public void setInstrument(net.minecraft.class_2766 instrument) {
            this.instrument = instrument;
        }
    }

    
    public static class Change extends NoteBlockEvent implements ICancellableEvent {
        private final Note oldNote;
        private final Octave oldOctave;

        public Change(net.minecraft.class_1937 world, net.minecraft.class_2338 pos, net.minecraft.class_2680 state, int oldNote, int newNote) {
            super(world, pos, state, newNote);
            this.oldNote = Note.fromId(oldNote);
            this.oldOctave = Octave.fromId(oldNote);
        }

        public Note getOldNote() {
            return oldNote;
        }

        public Octave getOldOctave() {
            return oldOctave;
        }
    }

    
    public static enum Note {
        F_SHARP,
        G,
        G_SHARP,
        A,
        A_SHARP,
        B,
        C,
        C_SHARP,
        D,
        D_SHARP,
        E,
        F;

        private static final Note[] values = values();

        static Note fromId(int id) {
            return values[id % 12];
        }
    }

    
    public static enum Octave {
        LOW,
        MID,
        HIGH; 

        static Octave fromId(int id) {
            return id < 12 ? LOW : id == 24 ? HIGH : MID;
        }
    }
}
