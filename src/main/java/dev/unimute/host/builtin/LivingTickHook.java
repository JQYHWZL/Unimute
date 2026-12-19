package dev.unimute.host.builtin;

import net.minecraft.class_1309;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 生物每 tick 的派发点：原版 {@code LivingEntity#tick}（{@code class_1309#method_5773()V}）的 HEAD。
 *
 * <p><b>为什么是这个方法、这个位置</b>（字节证据，不是印象）：Forge 47.4.28 打过补丁的客户端 jar 里，
 * {@code net.minecraft.world.entity.LivingEntity#m_8119_()}（= {@code method_5773} / {@code tick}）的头两条指令就是
 *
 * <pre>
 *   0: aload_0
 *   1: invokestatic  net/minecraftforge/common/ForgeHooks.onLivingTick:(Lnet/minecraft/world/entity/LivingEntity;)Z
 *   4: ifeq          8
 *   7: return
 *   8: aload_0
 *   9: invokespecial net/minecraft/world/entity/Entity.m_8119_:()V     // super.tick()
 * </pre>
 *
 * <p>也就是：**HEAD 上问一次，取消就整个 tick 不跑**（连 {@code super.tick()} 都不跑）。
 * 这正是 {@code LivingEvent.LivingTickEvent} 的 {@code @Cancelable} 语义，所以本处理器声明 {@code cancellable = true}，
 * 并且就在 HEAD 上判断——不放到 RETURN，那是「跑完了再取消」，语义相反。
 *
 * <p><b>接的是哪条缺口</b>：此前 {@code ForgeHooks.onLivingTick} 在整棵树上**零调用方**，
 * 于是订阅 {@code LivingEvent$LivingTickEvent} 的模组永远收不到回调，而「已投递表」早先还把它当成已派发。
 * 那一行已经移到「我们不代投递」表里（诚实缺口），本类把它接上之后移回「已投递」表——
 * 两表之间的移动由 {@code PostedForgeEventsCallerTest} 双向钉住：投递点必须有调用方，没接的不许装成已投递。
 *
 * <p><b>为什么要注入到 {@code class_1309} 而不是 {@code class_1297}</b>：{@code Entity#tick} 是所有实体共用的，
 * 注入在那里会让箭、船、掉落物也收到「生物 tick」事件；上游只在 {@code LivingEntity} 上发这个事件。
 * 两者 intermediary 名字相同（{@code method_5773}，覆写方法共用一个名字），区别只在目标类。
 *
 * <p>体型与 {@link ClientTickHook} 一致：宿主自建的注入源，不依赖任何模组声明；站点解析不到时引擎按缺席记账
 * （{@code builtin-site … state=absent}），日志里不会有「看起来派发了」的假象。
 */
@Mixin(targets = "net.minecraft.class_1309")
public final class LivingTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public LivingTickHook() {}

    @Inject(method = "method_5773()V", at = @At("HEAD"), cancellable = true)
    public void unimuteLivingTick(CallbackInfo ci) {
        if (ForgeHooks.onLivingTick((class_1309) (Object) this)) {
            ci.cancel();
        }
    }
}
