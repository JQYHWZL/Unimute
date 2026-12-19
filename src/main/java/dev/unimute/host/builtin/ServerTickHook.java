package dev.unimute.host.builtin;

import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 服务端主循环 tick 的派发点：{@code TickEvent.ServerTickEvent} 的 START/END。
 *
 * <p><b>锚点</b>：{@code MinecraftServer#tickServer(BooleanSupplier)}（{@code method_3748}）的头尾。
 * 这个方法就是「服务器一个 tick」的全部（刷怪、区块、实体、网络都在里面），所以 HEAD/RETURN 与上游补丁的
 * 两个位置一致。注意上游那个 {@code tick()}/{@code tickServer()} 在 1.20.1 里是**同一个**方法：
 * {@code tick()} 只做守卫然后转调 {@code tickServer(BooleanSupplier)}，锚后者才不会一 tick 派发两次。
 *
 * <p>{@code MinecraftServer} 在 intermediary 里<b>保留官方名</b>（SRG→intermediary 恒等），
 * 所以这里的 {@code targets} 与事件里的 {@code getServer()} 描述符都是 {@code net.minecraft.server.MinecraftServer}；
 * 写成 {@code class_1132}（{@code IntegratedServer}）能编过，但模组在 {@code getServer()} 上会 {@code NoSuchMethodError}。
 *
 * <p><b>为什么不取消</b>：{@code ServerTickEvent} 上游不是可取消事件。
 */
@Mixin(targets = "net.minecraft.server.MinecraftServer")
public final class ServerTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ServerTickHook() {}

    @Inject(method = "method_3748(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    public void unimuteServerTickStart(BooleanSupplier haveTime, CallbackInfo ci) {
        ForgeEventFactory.onPreServerTick(haveTime, (MinecraftServer) (Object) this);
    }

    @Inject(method = "method_3748(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    public void unimuteServerTickEnd(BooleanSupplier haveTime, CallbackInfo ci) {
        ForgeEventFactory.onPostServerTick(haveTime, (MinecraftServer) (Object) this);
    }
}
