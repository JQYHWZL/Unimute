package dev.unimute.host.builtin;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_7157;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 命令注册的注入点：原版 {@code Commands}（{@code class_2170}）构造器的 RETURN。
 *
 * <p><b>为什么是这个方法</b>：{@code RegisterCommandsEvent} 在上游是「分发器装配完成的那一刻」派发，
 * 而 {@code Commands#<init>(CommandSelection, CommandBuildContext)} 正是把原版命令全部填进
 * {@code dispatcher} 的那次构造（intermediary 名取自 {@code javap -p}：类 {@code net.minecraft.class_2170}，
 * 构造器 {@code (Lnet/minecraft/class_2170$class_5364;Lnet/minecraft/class_7157;)V}，
 * 分发器字段 {@code private final CommandDispatcher<class_2168> field_9832}）。
 * RETURN 是这个构造器里唯一能拿到「三样都就绪」的锚点。
 *
 * <p><b>为什么需要 {@code @Shadow}</b>：分发器是私有字段，处理器合进 {@code Commands} 之后读的就是宿主那条字段，
 * 与 {@link PlayerInteractHook} 读 {@code ServerPlayerGameMode#field_14008} 同一个形态。
 *
 * <p><b>派发逻辑在 {@link CommandRegisterDispatch}</b>：这里只负责把三样交给它。站点解析不到时引擎按缺席记账
 * （{@code builtin-site … state=absent … reason=…}），日志里不会有「看起来派发了」的假象。
 */
@Mixin(targets = "net.minecraft.class_2170")
public final class CommandRegisterHook {

    /** {@code Commands#field_9832}：原版命令分发器，构造完成时才填好。 */
    @Shadow
    private CommandDispatcher<class_2168> field_9832;

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public CommandRegisterHook() {}

    @Inject(method = "<init>(Lnet/minecraft/class_2170$class_5364;Lnet/minecraft/class_7157;)V",
            at = @At("RETURN"))
    public void unimuteOnCommandRegister(class_2170.class_5364 environment, class_7157 context, CallbackInfo ci) {
        CommandRegisterDispatch.fire(field_9832, environment, context);
    }
}
