package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端关卡 tick 的 Fabric 派发点：{@code ClientTickEvents.START_WORLD_TICK} / {@code END_WORLD_TICK}。
 *
 * <p><b>锚点</b>：{@code ClientLevel#tickEntities()}（{@code class_638#method_18116}）的 HEAD 与 RETURN，
 * 与上游 {@code ClientWorldMixin} 同一位置（上游的 {@code @Inject(method = "tickEntities", at = @At("HEAD"))}
 * 发 {@code START_WORLD_TICK}，{@code TAIL} 发 {@code END_WORLD_TICK}，refmap 原文
 * {@code "tickEntities": "Lnet/minecraft/class_638;method_18116()V"}）。
 *
 * <p>世界 tick 两族此前只有白名单外的 {@code no-dispatch-point} 缺口：锚点认得、注册被接受，但没有任何
 * 一行代码每个关卡 tick 调一次监听器。这里补的就是那个挂点——派发本体在 {@link ClientTickDispatch}，
 * 自证行仍是 {@code client-tick point=START_WORLD_TICK …} 那一族。
 *
 * <p>Forge 的 {@code TickEvent.LevelTickEvent} 在 {@code ClientLevel#tick}（{@code method_8441}）上，
 * 由 {@link ClientLevelTickHook} 派发；两者是两条独立注入点，不互相顶替。
 */
@Mixin(targets = "net.minecraft.class_638")
public final class ClientWorldTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ClientWorldTickHook() {}

    @Inject(method = "method_18116()V", at = @At("HEAD"))
    public void unimuteWorldTickStart(CallbackInfo ci) {
        ClientTickDispatch.dispatch(ClientTickDispatch.START_WORLD, this);
    }

    @Inject(method = "method_18116()V", at = @At("RETURN"))
    public void unimuteWorldTickEnd(CallbackInfo ci) {
        ClientTickDispatch.dispatch(ClientTickDispatch.END_WORLD, this);
    }
}
