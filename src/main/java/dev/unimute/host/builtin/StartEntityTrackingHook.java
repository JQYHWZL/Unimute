package dev.unimute.host.builtin;

import net.minecraft.class_1297;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 实体「被某个玩家开始追踪」的派发点：原版 {@code Entity#startSeenByPlayer}（{@code class_1297#method_5837}）的 RETURN。
 *
 * <p><b>为什么挂在这里而不是上游那一行</b>（字节证据 + 一处明说的差别）：
 * Forge 47.4.28 把 {@code onStartEntityTracking} 发在 {@code ServerEntity#addPairing(ServerPlayer)} 里，
 * 紧跟在它调用原版 {@code Entity#startSeenByPlayer(player)} 之后：
 *
 * <pre>
 *   43: aload_0; getfield f_8510_        // this.entity（ServerEntity 的私有字段）
 *   44: invokevirtual Entity.m_6457_:(LServerPlayer;)V      // startSeenByPlayer
 *   47: aload_0; getfield f_8510_
 *   51: aload_1
 *   52: invokestatic ForgeEventFactory.onStartEntityTracking:(LEntity;LPlayer;)V
 * </pre>
 *
 * <p>我们挂的是它调用的<b>那一条原版方法</b>：时刻相同、接收者相同，而且我们拿得到实体——
 * {@code ServerEntity.addPairing} 里实体是私有字段，注入处理器读不到（我们不做字段访问，也不该为这一条开先例）。
 * <b>明说的差别</b>：如果原版另有别处调 {@code startSeenByPlayer}，我们就会比上游多派一次。
 * 已核过 1.20.1 里 {@code ServerPlayer}/{@code LivingEntity}/{@code Player} 都不覆写它（`javap -p` 三个类各零命中），
 * 但「别处调用」这一点只有真实启动能证伪，写在这里而不是省略。
 *
 * <p>为什么目标类是 {@code class_1297}：{@code startSeenByPlayer} 只在 {@code Entity} 上声明，
 * 注入在这里覆盖所有实体（含玩家实体自己）。
 *
 * <p><b>接的是哪条缺口</b>：{@code onStartEntityTracking} 零调用方 → 订阅
 * {@code PlayerEvent$StartTracking} 的模组（从实体一进入视野就开始跟踪的那一类：指南针、实体雷达、
 * 单位框）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_1297")
public final class StartEntityTrackingHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public StartEntityTrackingHook() {}

    @Inject(method = "method_5837(Lnet/minecraft/class_3222;)V", at = @At("RETURN"))
    public void unimuteStartEntityTracking(class_3222 player, CallbackInfo ci) {
        ForgeEventFactory.onStartEntityTracking((class_1297) (Object) this, player);
    }
}
