// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/level/block/CreateFluidSourceEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.level.block;

import net.neoforged.neoforge.event.level.BlockEvent;
public class CreateFluidSourceEvent extends BlockEvent {
    private final boolean vanillaResult;
    private boolean canConvert;

    public CreateFluidSourceEvent(net.minecraft.class_1937 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state) {
        super(level, pos, state);
        this.vanillaResult = vanillaCanConvert(state, level);
        this.canConvert = this.vanillaResult;
    }

    @Override
    public net.minecraft.class_1937 getLevel() {
        return (net.minecraft.class_1937) super.getLevel();
    }

    public net.minecraft.class_3610 getFluidState() {
        return this.getState().method_26227();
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

    /** 1.20.1 的 {@code FlowingFluid#canConvertToSource(Level)} 是 protected；按上游语义原样调用。 */
    private static boolean vanillaCanConvert(net.minecraft.class_2680 state, net.minecraft.class_1937 level) {
        try {
            java.lang.reflect.Method method = net.minecraft.class_3609.class.getDeclaredMethod("method_15737", net.minecraft.class_1937.class);
            method.setAccessible(true);
            return Boolean.TRUE.equals(method.invoke(state.method_26227().method_15772(), level));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("调用 FlowingFluid#canConvertToSource 失败", failure);
        }
    }
}
