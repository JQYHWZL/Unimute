package dev.unimute.host.builtin;

import net.minecraft.class_310;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 渲染 tick 的派发点：{@code TickEvent.RenderTickEvent} 的 START/END，每帧一次。
 *
 * <p><b>锚点为什么是 {@code Minecraft#runTick(boolean)}</b>（{@code class_310#method_1523}）：
 * 1.20.1 的 {@code Minecraft} 没有一个独立的 {@code render()}，一帧的全部工作都在 {@code runTick} 里
 * （输入、tick、渲染各段都在这一个方法体内）。上游 Forge 把这两个事件挂在帧边界上，而 {@code runTick}
 * 就是我们能拿到的那条帧边界——它的 HEAD 是「这一帧开始」，RETURN 是「这一帧结束」。
 *
 * <p><b>与上游的差异（照实写，不粉饰）</b>：{@code runTick} 是<b>帧</b>，比「一次渲染提交」宽——
 * 它把这一帧的 tick 也算进来了。所以订阅方看到的调用次数与上游相同（一帧一次），但 END 那一侧发生在
 * 整帧收尾之后，而不是渲染提交之后。对只按帧计时的模组（FPS 计、动画插值、HUD 动画）没有区别；
 * 对「必须紧贴渲染前后的状态切换」那种用法，我们会比上游晚一点点。
 *
 * <p><b>计时参数取哪一份</b>：{@code Minecraft#getFrameTime()}（{@code method_1488()F}）——就是上游
 * {@code RenderTickEvent} 构造器里那个 {@code renderTickTime}（每帧的插值系数）。不写死 {@code 1.0f}：
 * 假值会让动画类模组按错的比例插值，那比少一个事件更难查。
 *
 * <p><b>为什么不取消</b>：{@code RenderTickEvent} 上游不是可取消事件，取消等于不出画面。
 */
@Mixin(targets = "net.minecraft.class_310")
public final class RenderTickHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public RenderTickHook() {}

    @Inject(method = "method_1523(Z)V", at = @At("HEAD"))
    public void unimuteRenderTickStart(boolean renderLevel, CallbackInfo ci) {
        ForgeEventFactory.onRenderTickStart(((class_310) (Object) this).method_1488());
    }

    @Inject(method = "method_1523(Z)V", at = @At("RETURN"))
    public void unimuteRenderTickEnd(boolean renderLevel, CallbackInfo ci) {
        ForgeEventFactory.onRenderTickEnd(((class_310) (Object) this).method_1488());
    }
}
