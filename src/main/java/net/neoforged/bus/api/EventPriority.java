package net.neoforged.bus.api;

/**
 * NeoForge 1.21.1 事件优先级（{@code net.neoforged.bus} 8.0.x 的 {@code EventPriority}）。
 *
 * <p>顺序即派发顺序：{@code HIGHEST} → {@code HIGH} → {@code NORMAL} → {@code LOW} → {@code LOWEST}
 * → {@code MONITOR}。宿主派发机按 ordinal 排序，并与 Forge 1.20.1 的 {@code net.minecraftforge.eventbus.api.EventPriority}
 * 同名同序，因此同一台派发机能服务两条线。
 */
public enum EventPriority {
    HIGHEST,
    HIGH,
    NORMAL,
    LOW,
    LOWEST,
    MONITOR
}
