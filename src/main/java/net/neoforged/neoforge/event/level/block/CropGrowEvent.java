// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/block/CropGrowEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level.block;

import net.neoforged.neoforge.event.level.BlockEvent;
public abstract class CropGrowEvent extends BlockEvent {
    public CropGrowEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state) {
        super(level, pos, state);
    }

    
    public static class Pre extends CropGrowEvent {
        private Result result = Result.DEFAULT;

        public Pre(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state) {
            super(level, pos, state);
        }

        
        public void setResult(Result result) {
            this.result = result;
        }

        
        public Result getResult() {
            return this.result;
        }

        public static enum Result {
            
            GROW,

            
            DEFAULT,

            
            DO_NOT_GROW;
        }
    }

    
    public static class Post extends CropGrowEvent {
        private final net.minecraft.class_2680 originalState;

        public Post(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 original, net.minecraft.class_2680 state) {
            super(level, pos, state);
            originalState = original;
        }

        
        public net.minecraft.class_2680 getOriginalState() {
            return originalState;
        }

        
        @Override
        public net.minecraft.class_2680 getState() {
            return super.getState();
        }
    }
}
