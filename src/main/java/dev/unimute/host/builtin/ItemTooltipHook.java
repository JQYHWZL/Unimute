package dev.unimute.host.builtin;

import java.util.List;
import net.minecraft.class_1657;
import net.minecraft.class_1799;
import net.minecraft.class_1836;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 物品提示行的注入点：原版 {@code ItemStack#getTooltipLines}（{@code class_1799#method_7950}）的 RETURN。
 *
 * <p><b>为什么是 RETURN 而不是 HEAD</b>：这条注入要改的是**原版已经组装好的那张表**——模组往表里加行、
 * 或者清空它。在 HEAD 上那张表还不存在，能拿到手的只有「还没组装的空壳」，模组加的行会被原版随后重建的表冲掉。
 * RETURN 处用 {@code cir.getReturnValue()} 取到的正是原版返回的那张可变表（上游补丁插的也是这个位置：
 * 在原方法最后 {@code return list;} 之前把 {@code list} 包一层事件再返回）。
 *
 * <p>取消语义：{@code ItemTooltipEvent} 上游不可取消，所以这里**没有** {@code cancellable = true}，
 * 处理器也从不读取消状态——模组能做的只有改表的内容。
 *
 * <p>描述符 {@code (Lnet/minecraft/class_1657;Lnet/minecraft/class_1836;)Ljava/util/List;} 由
 * {@code javap -p -s net.minecraft.class_1799} 复核（{@code method_7950}）。
 */
@Mixin(targets = "net.minecraft.class_1799")
public final class ItemTooltipHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ItemTooltipHook() {}

    @Inject(
            method = "method_7950(Lnet/minecraft/class_1657;Lnet/minecraft/class_1836;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true)
    public void unimuteTooltipLines(class_1657 player, class_1836 flags,
            CallbackInfoReturnable<List<?>> cir) {
        // `this` 就是那个 ItemStack：处理器被合进原版类，不需要 @Shadow 一条字段
        // （多一条 @Shadow 就多一个「合并后字段名对不上」的失败面，而这里要的东西形参给不全）。
        cir.setReturnValue((List<?>) ItemTooltipDispatch.lines(this, player, cir.getReturnValue(), flags));
    }
}
