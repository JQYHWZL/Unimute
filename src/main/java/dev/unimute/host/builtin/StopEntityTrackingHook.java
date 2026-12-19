package dev.unimute.host.builtin;

import net.minecraft.class_1297;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 实体「被某个玩家停止追踪」的派发点：原版 {@code Entity#stopSeenByPlayer}（{@code class_1297#method_5742}）的 RETURN。
 *
 * <p>与 {@link StartEntityTrackingHook} 成对：上游把 {@code onStopEntityTracking} 发在
 * {@code ServerEntity#removePairing(ServerPlayer)} 里，而那个方法的第一条语句就是调原版
 * {@code Entity#stopSeenByPlayer(player)}：
 *
 * <pre>
 *   0: aload_0; getfield f_8510_                       // ServerEntity.entity（私有字段）
 *   5: invokevirtual Entity.m_6452_:(LServerPlayer;)V  // stopSeenByPlayer
 *   …
 *  35: aload_0; getfield f_8510_; 39: aload_1
 *  40: invokestatic ForgeEventFactory.onStopEntityTracking:(LEntity;LPlayer;)V
 * </pre>
 *
 * <p>挂原版那一条的理由与 StartTracking 相同：实体在 {@code ServerEntity} 里是私有字段，注入处理器读不到，
 * 不为这一条开字段访问的先例。**同样明说的差别**：若原版另有别处调 {@code stopSeenByPlayer}，我们会多派一次。
 * 已核 1.20.1 里 {@code ServerPlayer}/{@code LivingEntity}/{@code Player} 都不覆写它。
 */
@Mixin(targets = "net.minecraft.class_1297")
public final class StopEntityTrackingHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public StopEntityTrackingHook() {}

    @Inject(method = "method_5742(Lnet/minecraft/class_3222;)V", at = @At("RETURN"))
    public void unimuteStopEntityTracking(class_3222 player, CallbackInfo ci) {
        ForgeEventFactory.onStopEntityTracking((class_1297) (Object) this, player);
    }
}
