package net.neoforged.bus.api;

/**
 * 事件总线接口（{@code net.neoforged.bus.api.IEventBus}）。
 *
 * <p><b>版本线</b>：{@code net.neoforged} 是 <b>1.21.1 线</b>的包名，<b>1.20.1 线不存在这个命名空间</b>——1.20.1 的 NeoForge 是 Forge 的软分叉，包名仍是 {@code net.minecraftforge}。真实源码树复算：{@code NeoForge@1.20.1} 826 个 java 里 {@code net/neoforged} 0 个、{@code FancyModLoader@1.20.1} 173 个里 0 个；对照 1.21.1 线同一仓库 1311/221 个全在该包下。判定与原文见 {@code tools/classgate/shims/neoforged/DECISIONS.tsv} 与同目录 {@code README.md}。
 *
 * <p>已实现：{@link #register(Object)}、{@link #unregister(Object)}、{@link #post(Event)}。
 * 未实现：直接挂监听器的重载（与「按注解登记对象」的形态不符），抛 {@link UnsupportedOperationException}。
 */
public interface IEventBus {

    /** 登记一个对象上的全部 {@link SubscribeEvent} 方法。 */
    void register(Object target);

    /** 注销一个已登记对象。 */
    void unregister(Object target);

    /** 投递一个事件。 */
    Event post(Event event);

    /** 未实现：直接挂监听器。 */
    default void addListener(EventPriority priority, Object listener) {
        throw new UnsupportedOperationException(
                "本加载器只支持「按 @SubscribeEvent 登记对象」，不支持直接挂监听器: " + listener);
    }
}
