// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/EffectParticleModificationEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

import java.util.Objects;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class EffectParticleModificationEvent extends LivingEvent {
    private final net.minecraft.class_1293 effect;
    private final net.minecraft.class_2394 originalOptions;
    private net.minecraft.class_2394 options;
    private boolean isVisible;

    public EffectParticleModificationEvent(net.minecraft.class_1309 entity, net.minecraft.class_1293 effect) {
        super(entity);
        this.effect = effect;
        this.isVisible = effect.isVisible();
        this.originalOptions = effect.getParticleOptions();
        this.options = this.originalOptions;
    }

    public net.minecraft.class_1293 getEffect() {
        return effect;
    }

    public net.minecraft.class_2394 getOriginalParticleOptions() {
        return originalOptions;
    }

    public net.minecraft.class_2394 getParticleOptions() {
        return options;
    }

    public void setParticleOptions( net.minecraft.class_2394 options) {
        this.options = Objects.requireNonNullElse(options, originalOptions);
    }

    public boolean isVisible() {
        return isVisible;
    }

    public void setVisible(boolean visible) {
        isVisible = visible;
    }
}
