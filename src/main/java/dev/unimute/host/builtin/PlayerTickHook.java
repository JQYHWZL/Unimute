package dev.unimute.host.builtin;

import net.minecraft.class_1309;
import net.minecraft.class_1657;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家 tick 的派发点：{@code TickEvent.PlayerTickEvent} 的 START/END。
 *
 * <p><b>为什么锚在 {@code LivingEntity#tick}（{@code class_1309#method_5773()V}）而不是 {@code Player#tick}</b>：
 * 上游是靠补丁给 {@code Player} 加一个 {@code tick()} 覆写，在 <b>super.tick() 前后</b>各投一次。我们没有补丁面，
 * 而 1.20.1 的 {@code Player}（{@code class_1657}）在 mojmap 里<b>没有自己的 {@code tick()}</b>——
 * 玩家那一份 tick 体就是继承来的 {@code LivingEntity#tick}。所以锚点只能取底类，再用 {@code instanceof}
 * 收窄到玩家：非玩家生物的 tick 进来后立刻返回，不造事件对象。
 *
 * <p><b>与上游的差异（要记着，别当成等价）</b>：上游的 pre 在 {@code super.tick()} 之前、post 在之后，
 * 本钩子取的是同一个方法的 HEAD 与 RETURN，<b>相对位置与上游一致</b>；差别只在「谁来触发」——
 * 我们是注入一次，上游是补丁。两端都会对所有 {@code Player}（客户端本机玩家与服务端每个玩家）触发。
 *
 * <p><b>为什么不取消</b>：{@code PlayerTickEvent} 上游不是可取消事件，取消等于停掉玩家的 tick。所以这里不声明
 * {@code cancellable}，也不碰 {@code ci}。
 *
 * <p>站点解析不到时引擎按缺席记账（{@code builtin-site … state=absent}），日志里不会有「看起来派发了」的假象。
 */
@Mixin(targets = "net.minecraft.class_1309")
public final class PlayerTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public PlayerTickHook() {}

    @Inject(method = "method_5773()V", at = @At("HEAD"))
    public void unimutePlayerTickStart(CallbackInfo ci) {
        if (((Object) this) instanceof class_1657 player) {
            ForgeEventFactory.onPlayerPreTick(player);
        }
    }

    @Inject(method = "method_5773()V", at = @At("RETURN"))
    public void unimutePlayerTickEnd(CallbackInfo ci) {
        if (((Object) this) instanceof class_1657 player) {
            ForgeEventFactory.onPlayerPostTick(player);
        }
    }
}
