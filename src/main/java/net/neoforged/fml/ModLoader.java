package net.neoforged.fml;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.fml.ModLoader}：我们只承载注入点面/钩子真正调到的两个静态方法。
 *
 * <p>{@code postEvent(T)} 与 {@code postEventWrapContainerInModOrder(T)} 在上游都返回同一个事件对象
 * （钩子写成 {@code return ModLoader.postEvent(new XxxEvent(...));}）。这里投到 {@code NeoForge.EVENT_BUS}。
 *
 * <p>未实现：上游 {@code postEventWrapContainerInModOrder} 的「按模组容器逐条投递、容器上下文切换」语义。
 * 我们还没有 NeoForge 线的 mod 总线，因此两条都按游戏总线投递——监听器收得到事件，但
 * {@code event.getContainer()} 那一类按模组过滤的写法拿不到容器。
 */
public final class ModLoader {

    private ModLoader() {
    }

    public static <T extends Event> T postEvent(T event) {
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    public static <T extends Event> T postEventWrapContainerInModOrder(T event) {
        NeoForge.EVENT_BUS.post(event);
        return event;
    }
}
