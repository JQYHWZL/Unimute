// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ComputeFovModifierEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class ComputeFovModifierEvent extends Event {
    private final net.minecraft.class_1657 player;
    private final float fovModifier;
    private float newFovModifier;

    
    public ComputeFovModifierEvent(net.minecraft.class_1657 player, float fovModifier) {
        this.player = player;
        this.fovModifier = fovModifier;
        this.setNewFovModifier((float) net.minecraft.class_3532.method_16436((float) (double) (float) (double) net.minecraft.class_310.method_1551().field_1690.method_42454().method_41753(), 1.0F, fovModifier));
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return player;
    }

    
    public float getFovModifier() {
        return fovModifier;
    }

    
    public float getNewFovModifier() {
        return newFovModifier;
    }

    
    public void setNewFovModifier(float newFovModifier) {
        this.newFovModifier = newFovModifier;
    }
}
