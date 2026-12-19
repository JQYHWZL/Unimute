package dev.unimute.host.builtin;

import java.util.function.BooleanSupplier;
import net.minecraft.class_638;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端关卡 tick 的派发点：{@code TickEvent.LevelTickEvent}（{@code side=CLIENT}）的 START/END。
 *
 * <p><b>锚点</b>：{@code ClientLevel#tick(BooleanSupplier)}（{@code class_638#method_8441}）。上游的补丁挂在
 * 同一个方法的头尾——{@code ClientLevel} 的 tick 体就是「这一帧这个关卡往前走一步」的全部，
 * 头尾正好是上游那两个位置，中间没有任何上游会跳过的地方。
 *
 * <p>{@code BooleanSupplier} 原样交给事件：上游 {@code LevelTickEvent#haveTime()} 就是问这个 supplier
 * （「这个 tick 还剩不到 50ms」），不自己另算一份时间。
 *
 * <p><b>为什么不取消</b>：{@code LevelTickEvent} 上游不是可取消事件，取消等于停掉这个关卡的 tick。
 *
 * <p>服务端那一半在 {@link ServerLevelTickHook}：两侧是两条独立注入点，任何一侧缺席都单独记
 * {@code builtin-site … state=absent}，不互相顶替。
 */
@Mixin(targets = "net.minecraft.class_638")
public final class ClientLevelTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ClientLevelTickHook() {}

    @Inject(method = "method_8441(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    public void unimuteLevelTickStart(BooleanSupplier haveTime, CallbackInfo ci) {
        ForgeEventFactory.onPreLevelTick((class_638) (Object) this, haveTime);
    }

    @Inject(method = "method_8441(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    public void unimuteLevelTickEnd(BooleanSupplier haveTime, CallbackInfo ci) {
        ForgeEventFactory.onPostLevelTick((class_638) (Object) this, haveTime);
    }
}
