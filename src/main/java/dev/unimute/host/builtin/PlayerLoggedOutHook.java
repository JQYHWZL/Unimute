package dev.unimute.host.builtin;

import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家断线（从玩家列表里移除）的派发点：原版 {@code PlayerList#remove(ServerPlayer)}（{@code class_3324#method_14611}）的 HEAD。
 *
 * <p><b>为什么是 HEAD</b>（字节证据）：Forge 47.4.28 把这次投递放在那个方法的**第一条语句**上——
 *
 * <pre>
 *   public void m_11286_(ServerPlayer);
 *     0: aload_1
 *     1: invokestatic ForgeEventFactory.firePlayerLoggedOut:(LPlayer;)V
 * </pre>
 *
 * <p>事件在移除之前发，订阅者还能读到「这个玩家还在表里」的状态（上游同序）。放 RETURN 会反过来。
 *
 * <p><b>接的是哪条缺口</b>：{@code firePlayerLoggedOut} 在整棵树上零调用方 → 订阅
 * {@code PlayerEvent$PlayerLoggedOutEvent} 的模组（退出时保存自定义数据、广播上下线的那一类）收不到回调。
 * 这是 H12 那 46 个投递点里的一条，派发表见 {@code handoffs/UNIM-228/h12-dispatch-table.md}。
 */
@Mixin(targets = "net.minecraft.server.players.class_3324")
public final class PlayerLoggedOutHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public PlayerLoggedOutHook() {}

    @Inject(method = "method_14611(Lnet/minecraft/class_3222;)V", at = @At("HEAD"))
    public void unimutePlayerLoggedOut(class_3222 player, CallbackInfo ci) {
        ForgeEventFactory.firePlayerLoggedOut(player);
    }
}
