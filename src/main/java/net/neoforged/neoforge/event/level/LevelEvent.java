// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/LevelEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class LevelEvent extends Event {
    private final net.minecraft.class_1936 level;

    public LevelEvent(net.minecraft.class_1936 level) {
        this.level = level;
    }

    
    public net.minecraft.class_1936 getLevel() {
        return level;
    }

    
    public static class Load extends LevelEvent {
        public Load(net.minecraft.class_1936 level) {
            super(level);
        }
    }

    
    public static class Unload extends LevelEvent {
        public Unload(net.minecraft.class_1936 level) {
            super(level);
        }
    }

    
    public static class Save extends LevelEvent {
        public Save(net.minecraft.class_1936 level) {
            super(level);
        }
    }

    
    public static class CreateSpawnPosition extends LevelEvent implements ICancellableEvent {
        private final net.minecraft.class_5268 settings;

        public CreateSpawnPosition(net.minecraft.class_1936 level, net.minecraft.class_5268 settings) {
            super(level);
            this.settings = settings;
        }

        public net.minecraft.class_5268 getSettings() {
            return settings;
        }
    }

    
    public static class PotentialSpawns extends LevelEvent implements ICancellableEvent {
        private final net.minecraft.class_1311 mobcategory;
        private final net.minecraft.class_2338 pos;
        
        private List<net.minecraft.class_5483.class_1964> list;
        private List<net.minecraft.class_5483.class_1964> view;

        public PotentialSpawns(net.minecraft.class_1936 level, net.minecraft.class_1311 category, net.minecraft.class_2338 pos, net.minecraft.class_6012<net.minecraft.class_5483.class_1964> oldList) {
            super(level);
            this.pos = pos;
            this.mobcategory = category;
            this.list = null;
            this.view = oldList.method_34994();
        }

        
        public net.minecraft.class_1311 getMobCategory() {
            return mobcategory;
        }

        
        public net.minecraft.class_2338 getPos() {
            return pos;
        }

        
        public List<net.minecraft.class_5483.class_1964> getSpawnerDataList() {
            return view;
        }

        private void makeList() {
            if (list == null) {
                list = new ArrayList<>(view);
                view = Collections.unmodifiableList(list);
            }
        }

        
        public void addSpawnerData(net.minecraft.class_5483.class_1964 data) {
            makeList();
            list.add(data);
        }

        
        public boolean removeSpawnerData(net.minecraft.class_5483.class_1964 data) {
            makeList();
            return list.remove(data);
        }
    }
}
