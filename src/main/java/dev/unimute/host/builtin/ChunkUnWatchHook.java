package dev.unimute.host.builtin;

import net.minecraft.class_1923;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家停止观察一个区块（{@code ChunkWatchEvent.UnWatch}）的派发点：原版
 * {@code ChunkMap#updateChunkTracking}（{@code class_3898#method_17241}）里
 * {@code player.untrackChunk(pos)} 之后、方法返回之前。
 *
 * <p><b>为什么不挂 RETURN</b>：这个方法有<b>两条</b> {@code return}——偏移 11 的那条是「玩家不在本维度，
 * 直接走人」，在这条上派发会让事件带着一个根本没被处理的 {@code ChunkPos} 出现（订阅者会以为区块被卸载了）。
 * 上游插的是 {@code untrackChunk} 之后那一条，所以锚点落在那次调用之后。
 *
 * <p><b>字节级证据一：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/server/level/ChunkMap.class}，{@code m_183754_}，即
 * {@code updateChunkTracking(ServerPlayer, ChunkPos, MutableObject, boolean, boolean)}）</b>：
 *
 * <pre>
 *    0: aload_1; invokevirtual ServerPlayer.m_9236_:()LLevel;
 *    5: getfield f_140133_:LServerLevel;   8: if_acmpne 88     // 维度不符 → 直接 return
 *   ...
 *   64: iload 5;  66: ifne 88
 *   69: iload 4;  71: ifeq 88
 *   74: aload_1
 *   75: aload_2
 *   76: invokevirtual #1816  // ServerPlayer.m_9088_:(LChunkPos;)V     // untrackChunk —— 锚点
 *   79: aload_1
 *   80: aload_2
 *   81: aload_0
 *   82: getfield      #266    // ChunkMap.f_140133_:LServerLevel;
 *   85: invokestatic  #1820  // ForgeEventFactory.fireChunkUnWatch:(LServerPlayer;LChunkPos;LServerLevel;)V
 *   88: return
 * </pre>
 *
 * <p><b>字节级证据二：原版同一段（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p -c net/minecraft/class_3898.class}）</b>：
 *
 * <pre>
 *   65: iload         5
 *   67: ifne          80
 *   70: iload         4
 *   72: ifeq          80
 *   75: aload_1
 *   76: aload_2
 *   77: invokevirtual #1673  // class_3222.method_14246:(Lnet/minecraft/class_1923;)V   // untrackChunk
 *   80: return
 * </pre>
 *
 * <p>{@code method_14246(Lclass_1923;)V} 在 {@code method_17241} 里<b>只出现 1 次</b>，
 * 所以 {@code ordinal = 0} 选中的就是这一条；落点取它之后一条（{@code shift = AFTER}），与上游插入点逐条对齐。
 *
 * <p><b>不需要捕获局部变量</b>：玩家与 {@code ChunkPos} 都是形参；{@code ServerLevel} 用
 * {@code player.method_51469()}（{@code ServerPlayer#serverLevel()}）——方法开头已经判过
 * 「玩家维度 == 本 map 维度」，否则早已 return，所以此刻两者必然同一个对象。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.fireChunkUnWatch} 在整棵树上零调用方，订阅
 * {@code ChunkWatchEvent.UnWatch} 的模组（离开区块时清缓存/撤监听的那一类）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_3898")
public final class ChunkUnWatchHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ChunkUnWatchHook() {}

    @Inject(
            method = "method_17241(Lnet/minecraft/class_3222;Lnet/minecraft/class_1923;Lorg/apache/commons/lang3/mutable/MutableObject;ZZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_3222;method_14246(Lnet/minecraft/class_1923;)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER),
            cancellable = false)
    public void unimuteChunkUnWatch(
            class_3222 player,
            class_1923 chunkPos,
            MutableObject<?> packet,
            boolean wasLoaded,
            boolean isLoaded,
            CallbackInfo ci) {
        ForgeEventFactory.fireChunkUnWatch(player, chunkPos, player.method_51469());
    }
}
