package dev.unimute.host.builtin;

import net.minecraft.class_1282;
import net.minecraft.class_1309;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 生物受击的注入点：原版 {@code LivingEntity#hurt}（{@code class_1309#method_5643}）的 HEAD。
 *
 * <p><b>为什么用 {@code ForgeHooks.onPlayerAttack} 而不是 {@code onLivingAttack}</b>：
 * 上游把 {@code LivingAttackEvent} 拆成两条入口——非玩家走 {@code onLivingAttack}（它自己会把玩家挡掉），
 * 玩家走 {@code Player#hurt} 上的 {@code onPlayerAttack}。我们只有这一个锚点，
 * 用 {@code onPlayerAttack}（无条件发事件）才能让**玩家与非玩家都收到**；
 * 用 {@code onLivingAttack} 会让玩家永远收不到这个事件，而日志里一切正常——
 * 这正是「已定义但无人消费」那类隐藏错误的形状。这两条的语义在
 * {@code ForgeHooks} 的注释里逐条写明，宿主侧不另写一份判据。
 *
 * <p>取消语义：{@code LivingAttackEvent} 上游 {@code @Cancelable}，取消即「这次攻击不发生」——
 * 处理器 {@code cir.setReturnValue(false)}，{@code hurt} 直接返回 {@code false}，伤害不再结算。
 * 这与上游补丁的位置和后果逐字一致。
 *
 * <p>描述符 {@code (Lnet/minecraft/class_1282;F)Z} 由 {@code javap -p -s net.minecraft.class_1309} 复核。
 */
@Mixin(targets = "net.minecraft.class_1309")
public final class LivingAttackHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public LivingAttackHook() {}

    @Inject(method = "method_5643(Lnet/minecraft/class_1282;F)Z", at = @At("HEAD"), cancellable = true)
    public void unimuteLivingAttack(class_1282 source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!ForgeHooks.onPlayerAttack((class_1309) (Object) this, source, amount)) {
            cir.setReturnValue(false);
        }
    }
}
