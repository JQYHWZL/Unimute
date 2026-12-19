package dev.unimute.host.builtin;

import net.minecraft.class_1657;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家重生复制（respawn/clone）的派发点：原版 {@code ServerPlayer#restoreFrom}（{@code class_3222#method_14203}）的 RETURN。
 *
 * <p><b>为什么是这个方法、这个位置</b>（字节证据）：Forge 47.4.28 打过补丁的客户端 jar 里，
 * {@code ServerPlayer#restoreFrom(ServerPlayer, boolean)} 复制完持久化数据之后的最后一条语句就是
 *
 * <pre>
 *   aload_0                                    // this = 新建的那个玩家
 *   aload_1                                    // that = 旧的（死掉的那个）玩家
 *   iload_2; ifne L; iconst_1; goto M; L: iconst_0; M:
 *   invokestatic ForgeEventFactory.onPlayerClone:(Player,Player,Z)V
 * </pre>
 *
 * <p>第三个实参是 {@code !keepEverything}（字节码里的 `ifne/iconst` 两步），也就是上游的 {@code wasDeath}。
 * 位置是 RETURN 而不是 HEAD：事件的意义是「复制完了，模组可以接着搬自己的数据」，放 HEAD 会读不到旧值。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.onPlayerClone} 在整棵树上零调用方，
 * 于是订阅 {@code PlayerEvent$Clone} 的模组（跨世界继承背包/等级/自定义数据的那一类）永远收不到回调。
 * 这一条与 {@link LivingTickHook}、{@link StartEntityTrackingHook} 是同一个缺口（UNIM-222 的三条之一）。
 */
@Mixin(targets = "net.minecraft.server.level.class_3222")
public final class PlayerCloneHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public PlayerCloneHook() {}

    @Inject(method = "method_14203(Lnet/minecraft/class_3222;Z)V", at = @At("RETURN"))
    public void unimutePlayerClone(class_3222 oldPlayer, boolean keepEverything, CallbackInfo ci) {
        ForgeEventFactory.onPlayerClone((class_1657) (Object) this, oldPlayer, !keepEverything);
    }
}
