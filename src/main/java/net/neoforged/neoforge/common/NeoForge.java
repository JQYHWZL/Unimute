package net.neoforged.neoforge.common;

import net.neoforged.bus.api.IEventBus;

/**
 * NeoForge 1.21.1 的总线锚点（{@code net.neoforged.neoforge.common.NeoForge}）。
 *
 * <p>{@link #EVENT_BUS} 是模组最常引用的那个字段（语料里 31 次引用）：它在 NeoForge 1.21.1 是游戏事件总线。
 * 上游用 {@code BusBuilder.builder().startShutdown().classChecker(...)} 建它——这里落到宿主的
 * {@code NeoForgeEventBus}：同一个派发机、总线名 {@code NEOFORGE}，真的登记、真的派发。
 *
 * <p>未实现（上游有、此处无）：{@code IModBusEvent} 的类检查（上游会拒绝把 mod-bus 事件投到游戏总线）；
 * 我们还没有 mod 总线这一档，投上去的监听器照常收得到，不会假装拒绝过。
 */
public class NeoForge {

    /** 游戏事件总线：NeoForge 1.21.1 的 {@code NeoForge.EVENT_BUS}。 */
    public static final IEventBus EVENT_BUS = dev.unimute.host.shims.NeoForgeEventBus.gameBus();
}
