// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/AdvancementEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public abstract class AdvancementEvent extends PlayerEvent {
    private final AdvancementHolder advancement;

    public AdvancementEvent(net.minecraft.class_1657 player, AdvancementHolder advancement) {
        super(player);
        this.advancement = advancement;
    }

    public AdvancementHolder getAdvancement() {
        return advancement;
    }

    
    public static class AdvancementEarnEvent extends AdvancementEvent {
        public AdvancementEarnEvent(net.minecraft.class_1657 player, AdvancementHolder earned) {
            super(player, earned);
        }
    }

    
    public static class AdvancementProgressEvent extends AdvancementEvent {
        private final net.minecraft.class_167 advancementProgress;
        private final String criterionName;
        private final AdvancementEvent.AdvancementProgressEvent.ProgressType progressType;

        public AdvancementProgressEvent(net.minecraft.class_1657 player, AdvancementHolder progressed, net.minecraft.class_167 advancementProgress, String criterionName, AdvancementEvent.AdvancementProgressEvent.ProgressType progressType) {
            super(player, progressed);
            this.advancementProgress = advancementProgress;
            this.criterionName = criterionName;
            this.progressType = progressType;
        }

        
        public net.minecraft.class_167 getAdvancementProgress() {
            return advancementProgress;
        }

        
        public String getCriterionName() {
            return criterionName;
        }

        
        public ProgressType getProgressType() {
            return progressType;
        }

        public enum ProgressType {
            GRANT, REVOKE
        }
    }
}
