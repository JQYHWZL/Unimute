// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/block/CreateFluidSourceEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level.block;

import net.neoforged.neoforge.common.extensions.IFluidStateExtension;
import net.neoforged.neoforge.event.level.BlockEvent;
public class CreateFluidSourceEvent extends BlockEvent {
    private final boolean vanillaResult;
    private boolean canConvert;

    public CreateFluidSourceEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state) {
        super(level, pos, state);
        this.vanillaResult = state.getFluidState().canConvertToSource(level, pos);
        this.canConvert = this.vanillaResult;
    }

    @Override
    public net.minecraft.class_1937 getLevel() {
        return (net.minecraft.class_1937) super.getLevel();
    }

    public net.minecraft.class_3610 getFluidState() {
        return this.getState().getFluidState();
    }

    
    public boolean getVanillaResult() {
        return this.vanillaResult;
    }

    
    public boolean canConvert() {
        return this.canConvert;
    }

    
    public void setCanConvert(boolean convert) {
        this.canConvert = convert;
    }
}
