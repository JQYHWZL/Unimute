// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterParticleProvidersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterParticleProvidersEvent extends Event implements IModBusEvent {
    private final net.minecraft.class_702 particleEngine;

    
    public RegisterParticleProvidersEvent(net.minecraft.class_702 particleEngine) {
        this.particleEngine = particleEngine;
    }

    
    @SuppressWarnings("deprecation")
    public <T extends net.minecraft.class_2394> void registerSpecial(net.minecraft.class_2396<T> type, net.minecraft.class_707<T> provider) {
        invoke("method_3043", type, provider);
    }

    
    @SuppressWarnings("deprecation")
    public <T extends net.minecraft.class_2394> void registerSprite(net.minecraft.class_2396<T> type, net.minecraft.class_707.class_8187<T> sprite) {
        invoke("method_49338", type, sprite);
    }

    
    @SuppressWarnings("deprecation")
    public <T extends net.minecraft.class_2394> void registerSpriteSet(net.minecraft.class_2396<T> type, Object registration) {
        invoke("method_18834", type, registration);
    }

    /** 1.20.1 的 {@code ParticleEngine.register} 三个重载是私有的（Forge 靠 access transformer 放宽）；这里反射调。 */
    private void invoke(String name, Object... args) {
        try {
            java.lang.reflect.Method method = null;
            for (java.lang.reflect.Method candidate : net.minecraft.class_702.class.getDeclaredMethods()) {
                if (candidate.getName().equals(name) && candidate.getParameterCount() == args.length) {
                    method = candidate;
                    break;
                }
            }
            if (method == null) {
                throw new IllegalStateException("ParticleEngine 上找不到 " + name + "/" + args.length);
            }
            method.setAccessible(true);
            method.invoke(particleEngine, args);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("注册粒子提供器失败：" + name, failure);
        }
    }
}
