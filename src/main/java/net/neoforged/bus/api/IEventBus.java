package net.neoforged.bus.api;

import java.util.function.Consumer;

/**
 * NeoForge 1.21.1 事件总线接口（{@code net.neoforged.bus} 8.0.x 的 {@code IEventBus}）。
 *
 * <p>公开面抄自语料实际引用的方法（含 {@code post} 返回 {@code Event}）：{@code register(Object)}、
 * 四个 {@code addListener} 重载、{@code unregister(Object)}、{@code post(Event)}。
 *
 * <p>实现落在 {@code dev.unimute.host.shims.NeoForgeEventBus}，与 Forge 线共用同一台派发机，
 * 但总线名是 {@code NEOFORGE}：两条总线的监听器互不投递。
 */
public interface IEventBus {

    void register(Object target);

    <T extends Event> void addListener(Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Class<T> eventType,
            Consumer<T> consumer);

    <T extends Event> void addListener(Class<T> eventType, Consumer<T> consumer);

    <T extends Event> T post(T event);

    void unregister(Object object);
}
