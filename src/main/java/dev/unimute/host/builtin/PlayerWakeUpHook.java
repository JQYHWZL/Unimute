package dev.unimute.host.builtin;

import net.minecraft.class_1657;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家起床（{@code PlayerWakeUpEvent}）的派发点：原版 {@code Player#stopSleepInBed}
 * （{@code class_1657#method_7358}）的 HEAD，也就是「起身动作」开始之前。
 *
 * <p><b>为什么是 HEAD</b>：上游 Forge 就把它插在方法的第一条语句之前——事件的意义是「这次起身要不要
 * 立刻同步/取消」，订阅者要在原版开始改状态（清床、发动画包、`super.stopSleeping`）之前看到它。
 * 挂在 RETURN 会让订阅者读到已经改完的状态。
 *
 * <p><b>字节级证据一：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/world/entity/player/Player.class}，{@code m_6145_}）</b>：
 *
 * <pre>
 *   0: aload_0
 *   1: iload_1
 *   2: iload_2
 *   3: invokestatic  #2389  // ForgeEventFactory.onPlayerWakeup:(LPlayer;ZZ)V
 *   6: aload_0
 *   7: invokespecial #2392  // LivingEntity.m_5796_:()V      // super.stopSleeping()
 *  10: aload_0
 *  11: invokevirtual #511   // m_9236_:()LLevel;
 *  14: instanceof    #2274  // class net/minecraft/server/level/ServerLevel
 * </pre>
 *
 * <p><b>字节级证据二：原版方法名与描述符（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p net/minecraft/class_1657.class}）</b>：{@code public void method_7358(boolean, boolean);}
 * ——与映射表 {@code srg-intermediary-a11f5271.tiny:2131: m (ZZ)V m_6145_ method_7358} 一致。
 * 方法体（{@code javap -p -c}）的第一条语句是 {@code aload_0}，所以 HEAD 与上游插入点同一点。
 *
 * <p><b>为什么挂在 {@code Player} 而不是 {@code ServerPlayer}</b>：{@code ServerPlayer#stopSleepInBed}
 * 覆写了它，但第一件事就是发动画包、随后 {@code invokespecial Player.m_6145_(ZZ)V}（偏移 30）——
 * 事件仍然在原版 {@code Player} 的这一行上发出，与上游补丁打在同一个类同一方法上完全一致；
 * 挂在子类上反而会漏掉客户端玩家与其它 Player 实现。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.onPlayerWakeup} 在整棵树上零调用方，订阅
 * {@code PlayerWakeUpEvent} 的模组（起床时重置视野/同步时间的那一类）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_1657")
public final class PlayerWakeUpHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public PlayerWakeUpHook() {}

    @Inject(method = "method_7358(ZZ)V", at = @At("HEAD"))
    public void unimutePlayerWakeUp(boolean wakeImmediately, boolean updateLevel, CallbackInfo ci) {
        ForgeEventFactory.onPlayerWakeup((class_1657) (Object) this, wakeImmediately, updateLevel);
    }
}
