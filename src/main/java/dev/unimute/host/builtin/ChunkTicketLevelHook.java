package dev.unimute.host.builtin;

import net.minecraft.class_3193;
import net.minecraft.class_3218;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 区块 ticket 等级变化（{@code ChunkTicketLevelUpdatedEvent}）的派发点：原版
 * {@code ChunkMap#updateChunkScheduling}（{@code class_3898#method_17217}）里 holder 新建/更新并落表之后。
 *
 * <p><b>为什么锚 field 而不是锚 put</b>：上游插在 {@code putfield field_17222}（脏标记）之后；锚
 * {@code Long2ObjectLinkedOpenHashMap.put} 会早三条指令（{@code pop; aload_0; iconst_1} 还没跑），
 * 事件里读到的 {@code ChunkMap} 状态与上游差一步。该字段在本方法里只写一次，{@code FIELD + AFTER} 精确。
 *
 * <p><b>字节级证据一：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/server/level/ChunkMap.class}，{@code m_140327_}）</b>：
 *
 * <pre>
 *   134: astore        4
 *   136: aload_0
 *   137: getfield      #204   // f_140129_:Long2ObjectLinkedOpenHashMap;
 *   140: lload_1
 *   141: aload         4
 *   143: invokevirtual #961   // put:(JLjava/lang/Object;)Ljava/lang/Object;
 *   146: pop
 *   147: aload_0
 *   148: iconst_1
 *   149: putfield      #963   // f_140140_:Z                ← 锚点（本方法只写一次）
 *   152: aload_0
 *   153: getfield      #266   // f_140133_:LServerLevel;
 *   156: lload_1
 *   157: iload         5      // oldLevel
 *   159: iload_3             // newLevel
 *   160: aload         4      // holder
 *   162: invokestatic  #969   // ForgeEventFactory.fireChunkTicketLevelUpdated:(LServerLevel;JIILChunkHolder;)V
 *   165: aload         4
 *   167: areturn
 * </pre>
 *
 * <p><b>字节级证据二：原版同一段（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p -c net/minecraft/class_3898.class}）</b>：
 *
 * <pre>
 *   net.minecraft.class_3193 method_17217(long, int, class_3193, int)
 *   136: aload_0
 *   137: getfield      #205   // field_17213:Long2ObjectLinkedOpenHashMap;
 *   140: lload_1
 *   141: aload         4
 *   143: invokevirtual #894   // put:(JLjava/lang/Object;)Ljava/lang/Object;
 *   146: pop
 *   147: aload_0
 *   148: iconst_1
 *   149: putfield      #896   // field_17222:Z
 *   152: aload         4
 *   154: areturn
 * </pre>
 *
 * <p>{@code field_17222} 在本方法里只写一次（另一个写入点在别的 {@code putfield} 上），
 * {@code ordinal = 0} 选中的就是这一条。
 *
 * <p><b>为什么用 {@code @Shadow}</b>：事件第一个实参是 {@code ChunkMap} 的 {@code field_17214}
 * （包可见），钩子类不在同一个包里，直接读编译不过。{@code @Shadow @Final} 让合并层把这个引用改指到目标类
 * 的字段——绑定不到时合并层带 {@code MERGE_SHADOW_MEMBER_ABSENT} 拒绝，不静默给 null。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.fireChunkTicketLevelUpdated} 零调用方，订阅
 * {@code ChunkTicketLevelUpdatedEvent} 的模组永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_3898")
public final class ChunkTicketLevelHook {

    @Shadow
    @org.spongepowered.asm.mixin.Final
    private class_3218 field_17214;

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ChunkTicketLevelHook() {}

    @Inject(
            method = "method_17217(JILnet/minecraft/class_3193;I)Lnet/minecraft/class_3193;",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/class_3898;field_17222:Z",
                    ordinal = 0,
                    shift = At.Shift.AFTER))
    public void unimuteChunkTicketLevel(
            long chunkPos,
            int newLevel,
            class_3193 holder,
            int oldLevel,
            CallbackInfo ci) {
        ForgeEventFactory.fireChunkTicketLevelUpdated(field_17214, chunkPos, oldLevel, newLevel, holder);
    }
}
