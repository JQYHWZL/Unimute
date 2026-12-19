package dev.unimute.host.builtin;

import net.minecraft.class_2818;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家开始观察一个区块（{@code ChunkWatchEvent.Watch}）的派发点：原版 {@code ChunkMap#updatePlayerStatus}
 * （{@code class_3898#method_18715}）的末尾——区块包与实体追踪包都发完之后、方法返回之前。
 *
 * <p><b>为什么不能挂在这条链的前一段</b>：这个事件在 Forge 的补丁里是 {@code updatePlayerStatus} 的最后
 * 一条语句，理由是订阅者要的是「这个玩家已经收到区块与区块内实体」的那个时刻；挂在 {@code updateChunkTracking}
 * 的入口会让事件早于区块包，订阅者去查客户端状态时读到的是「还没到」。
 *
 * <p><b>字节级证据一：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/server/level/ChunkMap.class}，{@code m_183760_}，即
 * {@code updatePlayerStatus(ServerPlayer, MutableObject, LevelChunk)}）</b>：
 *
 * <pre>
 *   ...（区块包发送、实体追踪两个循环）
 *   319: goto          281
 *   322: aload_1                 // 形参 1：ServerPlayer
 *   323: aload_3                 // 形参 3：LevelChunk
 *   324: aload_0
 *   325: getfield      #266      // ChunkMap.f_140133_:Lnet/minecraft/server/level/ServerLevel;
 *   328: invokestatic  #2449     // ForgeEventFactory.fireChunkWatch:(LServerPlayer;LLevelChunk;LServerLevel;)V
 *   331: return
 * </pre>
 *
 * <p><b>字节级证据二：原版这一段的形态（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p -c net/minecraft/class_3898.class}）</b>：同名方法 {@code method_18715} 的末尾是
 * {@code 313: goto 275}（第二个追踪循环）→ {@code 316: return}，也就是说上游插的那一行对应原版里
 * <b>唯一的一条 {@code return} 之前</b>。所以这条的锚点是 {@code @At("RETURN")}——不是省事：它附近的
 * 每一条 INVOKE（{@code ServerGamePacketListenerImpl.method_14364}）都住在「有没有实体要发」的条件分支里，
 * 用它们做锚点会让事件随分支条件时有时无。
 *
 * <p><b>这条不需要捕获局部变量</b>：上游压栈的正是形参 1（玩家）与形参 3（{@code LevelChunk}），
 * 形参直接可取；{@code LocalVariableTable} 里的 {@code list}/{@code list1} 是循环用的临时集合，与事件无关。
 * 需要的 {@code ServerLevel} 由区块自己答（{@code class_2818#method_12200()} 返回 {@code Level}，
 * 在这个调用链里一定是 {@code class_3218}）——与上游读 {@code ChunkMap.f_140133_} 是同一个对象。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.fireChunkWatch} 在整棵树上零调用方，订阅
 * {@code ChunkWatchEvent.Watch} 的模组（进入区块时扫一遍方块/实体的那一类）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_3898")
public final class ChunkWatchHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ChunkWatchHook() {}

    @Inject(
            method = "method_18715(Lnet/minecraft/class_3222;Lorg/apache/commons/lang3/mutable/MutableObject;Lnet/minecraft/class_2818;)V",
            at = @At("RETURN"))
    public void unimuteChunkWatch(class_3222 player, MutableObject<?> packet, class_2818 chunk, CallbackInfo ci) {
        ForgeEventFactory.fireChunkWatch(player, chunk, (class_3218) chunk.method_12200());
    }
}
