package dev.unimute.host.builtin;

import net.minecraft.class_1936;
import net.minecraftforge.event.level.LevelEvent;

/**
 * 关卡装载/卸载事件的派发：{@link LevelLoadHook}（{@code ClientLevel} 构造器 RETURN）与
 * {@link LevelUnloadHook}（{@code Minecraft#setLevel} HEAD）各自的投递出口。
 *
 * <h2>为什么两条事件放在一个类里</h2>
 *
 * <p>{@code LevelEvent$Load} 与 {@code LevelEvent$Unload} 是一对：模组按维度缓存的数据「在 Load 时建、
 * 在 Unload 时清」，少发一条，另一条就变成泄漏或空指针。把它们放在同一个派发类里，读的人一眼能看到
 * 两条投递点在同一个文件、同一段语义下——分成两个文件，下一个人改一条时很容易漏掉另一条。
 *
 * <h2>为什么必须真投递而不是记表放行</h2>
 *
 * <p>订阅扫描器对「两张投递表里都没有」的 Forge 事件记 {@code EVENT_UNMAPPED}。往
 * {@code DispatchSites} 里加一行等于对扫描器说「这条真的会派发」——那句话要能核，所以这里是真的把事件
 * 交给 {@link dev.unimute.host.EventDispatch}（按类型、按优先级、按总线），不是一句占位。
 *
 * <h2>取消语义照上游</h2>
 *
 * <p>{@code LevelEvent$Load/Unload} 在上游都<b>不可取消</b>（{@code LevelEvent} 不带 {@code @Cancelable}），
 * 所以这里只 {@code post}，从不读取消状态、也不拦原版。
 */
public final class LevelEventDispatch {

    private LevelEventDispatch() {}

    /**
     * 关卡装载完成：只发 {@link LevelEvent.Load}，不拦原版。
     *
     * <p>落点与上游同一时刻：{@code forge-1.20.1-47.4.28-client.jar} 的
     * {@code net.minecraft.client.multiplayer.ClientLevel} 构造器末尾就是
     * {@code MinecraftForge.EVENT_BUS.post(new LevelEvent.Load(this))}，其后紧接 {@code return}。
     */
    public static void loaded(class_1936 level) {
        dev.unimute.host.EventDispatch.post(new LevelEvent.Load(level));
    }

    /**
     * 关卡卸载：只发 {@link LevelEvent.Unload}，不拦原版。
     *
     * <p>落点与上游同一时刻：上游 {@code Minecraft#setLevel} 一进来就为「旧关卡」发 Unload
     * （{@code if (this.level != null) post(new LevelEvent.Unload(this.level))}），然后才换上新关卡。
     */
    public static void unloaded(class_1936 level) {
        dev.unimute.host.EventDispatch.post(new LevelEvent.Unload(level));
    }
}
