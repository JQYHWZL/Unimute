package dev.unimute.host.builtin;

import net.minecraft.class_1282;
import net.minecraft.class_1309;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 生物死亡的派发点：原版 {@code LivingEntity#die}（{@code class_1309#method_6078(Lclass_1282;)V}）的 HEAD。
 *
 * <p>落点与上游同位置：Forge 47.4.28 在 {@code LivingEntity#die} 开头就问一次
 * {@code ForgeHooks.onLivingDeath(this, source)}，返回真（事件被取消）时直接 {@code return}——
 * 也就是「这次死亡不结算」。所以这里声明 {@code cancellable = true}、在 HEAD 判断并 {@code cancel()}，
 * 不放到 RETURN（那是「人都死了再取消」，语义相反）。
 *
 * <p>此前 {@code ForgeHooks.onLivingDeath} 在整棵树上零调用方（投递点写好了、没有钩子去调），
 * 订阅 {@code LivingDeathEvent} 的模组永远收不到回调，被记成 {@code EVENT_UNMAPPED}。
 *
 * <p>不是 {@code ServerPlayer#die}：那一条会先做玩家专属的事再调 {@code super.die}，
 * 而超类这一层是所有活体（玩家与非玩家）的共同入口，上游也在这同一层发事件。
 */
@Mixin(targets = "net.minecraft.class_1309")
public final class LivingDeathHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public LivingDeathHook() {}

    @Inject(method = "method_6078(Lnet/minecraft/class_1282;)V", at = @At("HEAD"), cancellable = true)
    public void unimuteLivingDeath(class_1282 source, CallbackInfo ci) {
        if (ForgeHooks.onLivingDeath((class_1309) (Object) this, source)) {
            ci.cancel();
        }
    }
}
