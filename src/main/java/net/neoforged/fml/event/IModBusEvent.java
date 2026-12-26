package net.neoforged.fml.event;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.fml.event.IModBusEvent}（上游属 FancyModLoader）。
 *
 * <p>标记接口：实现它的事件应当投到模组自己的 mod 总线，而不是游戏总线
 * （{@code RegisterColorHandlersEvent}、{@code ModelEvent}、{@code RegisterParticleProvidersEvent} 等）。
 * 我们还没有 NeoForge 线的 mod 总线，因此这些事件与其它事件一样落在 {@code NEOFORGE} 总线里。
 */
public interface IModBusEvent {
}
