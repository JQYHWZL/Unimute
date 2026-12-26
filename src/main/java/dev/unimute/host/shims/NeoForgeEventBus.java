package dev.unimute.host.shims;

import dev.unimute.host.EventDispatch;
import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;

/**
 * NeoForge 1.21.1 线的事件总线实现：{@code NeoForge.EVENT_BUS} 拿到的是这唯一一条。
 *
 * <p>登记与派发都落在宿主的 {@link EventDispatch} 上，但总线名是 {@link EventDispatch#BUS_NEOFORGE}：
 * Forge 线的监听器收不到 NeoForge 的事件，反之亦然。
 *
 * <p>与 Forge 线一样，{@code register(Object)} 扫 {@code @SubscribeEvent}（这次是
 * {@code net.neoforged.bus.api.SubscribeEvent}）方法，{@code addListener(Consumer)} 走静态类型解析，
 * 带显式事件类型的重载直接把类型交给派发机——三条都是真登记、真派发。
 */
public final class NeoForgeEventBus implements IEventBus {

    private static final IEventBus GAME = new NeoForgeEventBus();

    private NeoForgeEventBus() {
    }

    /** 进程里唯一的那一条 {@code NeoForge.EVENT_BUS}。 */
    public static IEventBus gameBus() {
        return GAME;
    }

    @Override
    public void register(Object target) {
        EventDispatch.register(target, EventDispatch.BUS_NEOFORGE);
    }

    @Override
    public <T extends Event> void addListener(Consumer<T> consumer) {
        EventDispatch.registerConsumer(consumer, EventPriority.NORMAL.name(), EventDispatch.BUS_NEOFORGE);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer) {
        EventDispatch.registerConsumer(consumer, priority.name(), EventDispatch.BUS_NEOFORGE);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled,
            Consumer<T> consumer) {
        EventDispatch.registerConsumer(consumer, priority.name(), EventDispatch.BUS_NEOFORGE,
                receiveCancelled);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled,
            Class<T> eventType, Consumer<T> consumer) {
        EventDispatch.registerTypedConsumer(consumer, priority.name(), receiveCancelled, eventType,
                EventDispatch.BUS_NEOFORGE);
    }

    @Override
    public <T extends Event> void addListener(Class<T> eventType, Consumer<T> consumer) {
        EventDispatch.registerTypedConsumer(consumer, EventPriority.NORMAL.name(), true, eventType,
                EventDispatch.BUS_NEOFORGE);
    }

    @Override
    public <T extends Event> T post(T event) {
        EventDispatch.post(event);
        return event;
    }

    @Override
    public void unregister(Object object) {
        EventDispatch.unregister(object, EventDispatch.BUS_NEOFORGE);
    }
}
