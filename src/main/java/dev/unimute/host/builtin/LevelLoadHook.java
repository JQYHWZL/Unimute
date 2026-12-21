package dev.unimute.host.builtin;

import java.util.function.Supplier;
import net.minecraft.class_5321;
import net.minecraft.class_634;
import net.minecraft.class_638;
import net.minecraft.class_6880;
import net.minecraft.class_761;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code LevelEvent.Load} 的派发点：原版 {@code ClientLevel}（{@code class_638}）构造器的 RETURN。
 *
 * <p><b>为什么是构造器 RETURN</b>：上游 Forge 47.4.28 在 {@code ClientLevel} 构造器最后一条语句
 * {@code MinecraftForge.EVENT_BUS.post(new LevelEvent.Load(this))} 之后才 {@code return}——那一刻新关卡
 * 的字段（chunkSource、chunkSource 之外的服务端数据、维度特效…）全部就绪，模组在 Load 里读关卡不会读到半成品。
 *
 * <p><b>字节级证据（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net.minecraft.client.multiplayer.ClientLevel.class}）</b>：构造器末尾
 * {@code 233: getstatic MinecraftForge.EVENT_BUS; 236: new LevelEvent$Load; ... 241: invokespecial
 * LevelEvent$Load.<init>:(LLevelAccessor;)V; 244: invokeinterface IEventBus.post; 249: pop; 250: return}。
 * 我们的宿主跑的是原版 intermediary 字节码（没有这条 post），所以由本注入点补上同一时刻的同一次投递。
 *
 * <p><b>构造器描述符的来源</b>：{@code libs/minecraft-1.20.1-intermediary.jar} 里
 * {@code class_638.<init>} 的唯一描述符是
 * {@code (Lclass_634;Lclass_638$class_5271;Lclass_5321;Lclass_6880;IILjava/util/function/Supplier;Lclass_761;ZJ)V}，
 * 由 {@code LevelLoadHookAnchorTest} 在编译视图上逐字复核。
 *
 * <p><b>不取消</b>：{@code LevelEvent$Load} 上游不可取消，所以这里没有 {@code cancellable = true}。
 */
@Mixin(targets = "net.minecraft.class_638")
public final class LevelLoadHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public LevelLoadHook() {}

    @Inject(
            method = "<init>(Lnet/minecraft/class_634;Lnet/minecraft/class_638$class_5271;Lnet/minecraft/class_5321;"
                    + "Lnet/minecraft/class_6880;IILjava/util/function/Supplier;Lnet/minecraft/class_761;ZJ)V",
            at = @At("RETURN"))
    public void unimuteLevelLoaded(
            class_634 listener,
            class_638.class_5271 levelData,
            class_5321 dimensionKey,
            class_6880 dimensionType,
            int viewDistance,
            int simulationDistance,
            Supplier profiler,
            class_761 renderer,
            boolean debug,
            long seed,
            CallbackInfo ci) {
        LevelEventDispatch.loaded((net.minecraft.class_1936) (Object) this);
    }
}
