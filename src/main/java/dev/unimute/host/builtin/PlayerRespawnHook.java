package dev.unimute.host.builtin;

import java.util.Optional;
import net.minecraft.class_1657;
import net.minecraft.class_2338;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/**
 * 玩家重生（{@code PlayerEvent$PlayerRespawnEvent}）的派发点：原版 {@code PlayerList#respawn}
 * （{@code class_3324#method_14556}）里新玩家血量设好之后、床重生音效之前。
 *
 * <p><b>为什么不能挂 HEAD / RETURN</b>：HEAD 时新玩家还没构造出来（{@code new ServerPlayer} 在偏移 109），
 * RETURN 时重生包、命令树、音效都已经发完——上游 Forge 把事件插在整段中间，是因为订阅者要拿到
 * 「已经建好、血量已设、但客户端的重生流程还没完全走完」的那个实例。两个端点都取不到这个时刻。
 *
 * <p><b>字节级证据一：锚点指令是原版里的真实调用（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p -c net/minecraft/class_3324.class}）</b>：
 *
 * <pre>
 *   // public class_3222 method_14556(class_3222, boolean)   —— mojmap: PlayerList#respawn(ServerPlayer, boolean)
 *   719: aload         9
 *   721: aload         9
 *   723: invokevirtual #1345  // Method net/minecraft/class_3222.method_6032:()F      // getHealth
 *   726: invokevirtual #1349  // Method net/minecraft/class_3222.method_6033:(F)V     // setHealth —— 锚点
 *   729: iload         10
 *   731: ifeq          782
 * </pre>
 *
 * <p>{@code method_6033(F)V} 在 {@code method_14556} 里<b>只出现 1 次</b>（本类全类也只出现 1 次），
 * 所以 {@code ordinal = 0} 选中的就是这一条；位移取 1 条（{@code shift = AFTER}），落点落在偏移 729 的
 * {@code iload 10} 之前——那正是上游插入事件的位置。
 *
 * <p><b>字节级证据二：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/server/players/PlayerList.class}，同一方法 {@code m_11236_}）</b>：
 *
 * <pre>
 *   720: aload         9        // 新建的 ServerPlayer（局部变量表 slot 9，serverplayer，128..792）
 *   722: aload         9
 *   724: invokevirtual #1415    // ServerPlayer.m_21223_:()F      // getHealth
 *   727: invokevirtual #1419    // ServerPlayer.m_21153_:(F)V     // setHealth
 *   730: aload         9        // 事件拿的是这个实例，不是形参（形参是旧玩家）
 *   732: iload_2                // respawn 的第 2 个形参 endConquered
 *   733: invokestatic  #1423    // ForgeEventFactory.firePlayerRespawnEvent:(LPlayer;Z)V
 * </pre>
 *
 * <p>偏移 733 只是佐证：两边的指令序列逐条对齐（本地视图同样是 getHealth → setHealth → 分支），
 * 所以锚定 {@code method_6033} 并位移 1 条，与上游插入点等价。以后映射表或补丁版本变了，偏移会失效，
 * 而 {@code owner + name + descriptor + ordinal} 不会——判据只用后者。
 *
 * <p><b>为什么要捕获局部变量</b>：事件携带的是偏移 730 压栈的<b>新玩家</b>（局部变量表 slot 9），
 * 而 {@code @Inject} 处理器形参拿到的是被注入方法的形参（旧玩家 slot 1）。上游在这里传的是新玩家，
 * 订阅者用错实例的后果是「事件里改的东西落在已经下线的实体上」，且不报错。所以按上游
 * {@code LocalCapture.CAPTURE_FAILHARD} 捕获落点处的整帧，按槽位顺序取到 slot 9：
 *
 * <pre>
 *   Start  Length  Slot  Name         Signature
 *       0     792     0  this         Lnet/minecraft/server/players/PlayerList;
 *       0     792     1  p_11237_     Lnet/minecraft/server/level/ServerPlayer;   // 旧玩家
 *       0     792     2  p_11238_     Z                                            // endConquered
 *      27     765     3  blockpos     Lnet/minecraft/core/BlockPos;
 *      33     759     4  f            F
 *      39     753     5  flag         Z
 *      52     740     6  serverlevel  Lnet/minecraft/server/level/ServerLevel;
 *      82     710     7  optional     Ljava/util/Optional;
 *     109     683     8  serverlevel1 Lnet/minecraft/server/level/ServerLevel;
 *     128     664     9  serverplayer Lnet/minecraft/server/level/ServerPlayer;   // 新玩家，本钩子要的实例
 * </pre>
 *
 * <p>帧是整段捕获而不是只取一格：上游 {@code LocalCapture} 的语义就是「从第一个非形参槽起、按槽位升序、
 * 只取此刻在作用域的条目」（{@code CallbackInjector.java:709-723}），处理器少收允许、跳格不允许。
 * 捕获不到（目标方法没有局部变量表、或帧与签名对不上）时引擎在变换期就带码拒绝
 * （{@code INJECT_LOCALS_WITHOUT_LVT} / {@code INJECT_LOCALS_SIGNATURE_UNMATCHED} /
 * {@code INJECT_LOCALS_EMPTY_FRAME}，见 {@code TransformRejectionCode}），<b>不会静默跳过</b>。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.firePlayerRespawnEvent} 在整棵树上零调用方，
 * 订阅 {@code PlayerEvent$PlayerRespawnEvent} 的模组（按重生后状态重算属性的那一类）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_3324")
public final class PlayerRespawnHook {

    // 处理器由 {@code MixinMerge} 以**实例方法**形式合入目标类，跑在目标实例上（`this` 是那个
    // `class_3324`），引擎从不实例化本类——所以这里不写构造器。写上它只会多一条谁都不调的成员。

    @Inject(
            method = "method_14556(Lnet/minecraft/class_3222;Z)Lnet/minecraft/class_3222;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_3222;method_6033(F)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER),
            locals = LocalCapture.CAPTURE_FAILHARD)
    public void unimutePlayerRespawn(
            class_3222 oldPlayer,
            boolean endConquered,
            CallbackInfoReturnable<class_3222> cir,
            class_2338 blockpos,
            float yaw,
            boolean spawnForced,
            class_3218 targetLevel,
            Optional<?> spawnPos,
            class_3218 spawnLevel,
            class_3222 newPlayer) {
        ForgeEventFactory.firePlayerRespawnEvent((class_1657) newPlayer, endConquered);
    }
}
