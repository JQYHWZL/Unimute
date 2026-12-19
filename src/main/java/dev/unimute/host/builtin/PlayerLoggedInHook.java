package dev.unimute.host.builtin;

import net.minecraft.class_2535;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家登录完成的派发点：{@code PlayerEvent.PlayerLoggedInEvent}。
 *
 * <p><b>锚点</b>：{@code PlayerList#placeNewPlayer(Connection, ServerPlayer)}
 * （{@code class_3324#method_14570}）的 RETURN——上游补丁就是在「玩家已经加进列表、世界已经发过去」之后
 * 投这一次；RETURN 与那个位置对齐，HEAD 会早于玩家真正进入世界。集成服务器（单人世界）同样经过这个方法，
 * 所以单人档也能收到。
 *
 * <p><b>参数取第二个</b>：{@code placeNewPlayer} 的两个实参是 {@code (连接, 玩家)}；事件要的是玩家。
 * 第一个实参（{@code class_2535}，连接对象）只用于签名匹配，不参与派发。
 *
 * <p><b>没有配套的登出点</b>：{@code PlayerLoggedOutEvent} 的锚在 {@code PlayerList#remove}，
 * 本轮没接——它不在这次接的五条里，缺口按「投递点缺席」记在启动摘要，不在这里假装成已派发。
 *
 * <p><b>为什么不取消</b>：{@code PlayerLoggedInEvent} 上游不是可取消事件。
 */
@Mixin(targets = "net.minecraft.class_3324")
public final class PlayerLoggedInHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public PlayerLoggedInHook() {}

    @Inject(method = "method_14570(Lnet/minecraft/class_2535;Lnet/minecraft/class_3222;)V", at = @At("RETURN"))
    public void unimutePlayerLoggedIn(class_2535 connection, class_3222 player, CallbackInfo ci) {
        ForgeEventFactory.firePlayerLoggedIn(player);
    }
}
