package dev.unimute.host.builtin;

import java.util.function.BooleanSupplier;
import net.minecraft.class_3218;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 服务端关卡 tick 的派发点：{@code TickEvent.LevelTickEvent}（{@code side=SERVER}）的 START/END。
 *
 * <p><b>锚点</b>：{@code ServerLevel#tick(BooleanSupplier)}（{@code class_3218#method_18765}），
 * 与上游补丁同一个方法、同样的头尾。客户端那一半在 {@link ClientLevelTickHook}。
 *
 * <p>两侧不共用一条注入点，因为它们是两个类、两个方法；合成一条的后果是「客户端派发了，服务端没派发，
 * 而记录表上一行看不出是哪一侧」。
 *
 * <p><b>为什么不取消</b>：{@code LevelTickEvent} 上游不是可取消事件。
 */
@Mixin(targets = "net.minecraft.class_3218")
public final class ServerLevelTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ServerLevelTickHook() {}

    @Inject(method = "method_18765(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    public void unimuteLevelTickStart(BooleanSupplier haveTime, CallbackInfo ci) {
        ForgeEventFactory.onPreLevelTick((class_3218) (Object) this, haveTime);
    }

    @Inject(method = "method_18765(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    public void unimuteLevelTickEnd(BooleanSupplier haveTime, CallbackInfo ci) {
        ForgeEventFactory.onPostLevelTick((class_3218) (Object) this, haveTime);
    }
}
