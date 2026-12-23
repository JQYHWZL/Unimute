package dev.unimute.host.builtin;

import net.minecraft.class_437;
import net.minecraft.class_638;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code LevelEvent.Unload} 的派发点：原版 {@code Minecraft}（{@code class_310}）的<b>两个</b>换关卡入口。
 *
 * <ul>
 *   <li>{@code setLevel(ClientLevel)}（{@code method_1481}）HEAD：换维度 / 进世界时，为<b>旧关卡</b>发 Unload；</li>
 *   <li>{@code clearLevel(Screen)}（{@code method_18096}）HEAD：<b>退出世界回标题</b>时，为当前关卡发 Unload。</li>
 * </ul>
 *
 * <p><b>为什么必须两处都接</b>：Forge 47.4.28 的 {@code LevelEvent.Unload} 在这两处各发一次——只挂
 * {@code setLevel}，模组在「退到标题界面」这条最常走的路上永远收不到 Unload，它在 Load 时建起的按维度缓存
 * 只会泄漏，既不清理也不重建。这是「接上了但静默少做」的典型形态，所以两处都写。
 *
 * <p><b>字节级证据（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net.minecraft.client.Minecraft.class}）</b>：{@code setLevel} 以
 * {@code getfield this.level; ifnull; getstatic EVENT_BUS; new LevelEvent$Unload; getfield this.level; post}
 * 开头；{@code clearLevel} 在同一位置对 {@code field_1687} 发同一条 Unload（两处都是「旧关卡非空才发」）。
 *
 * <p><b>名字来源</b>：{@code libs/maps/mojmap-intermediary-a577a487.tiny}——{@code setLevel(ClientLevel)} →
 * {@code method_1481}，{@code clearLevel(Screen)} → {@code method_18096}，字段 {@code level} → {@code field_1687}；
 * 均由 {@code LevelEventHooksTest} 在编译视图上逐字复核。
 *
 * <p><b>不取消</b>：{@code LevelEvent$Unload} 上游不可取消，所以这里没有 {@code cancellable = true}。
 */
@Mixin(targets = "net.minecraft.class_310")
public final class LevelUnloadHook {

    /** {@code Minecraft#level}：当前客户端关卡；HEAD 时仍是即将被替换/清掉的旧关卡。 */
    @Shadow
    private class_638 field_1687;

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public LevelUnloadHook() {}

    /** 换维度 / 进世界：旧关卡在 {@code field_1687} 还活着时发 Unload。 */
    @Inject(method = "method_1481(Lnet/minecraft/class_638;)V", at = @At("HEAD"))
    public void unimuteLevelReplaced(class_638 newLevel, CallbackInfo ci) {
        if (field_1687 != null) {
            LevelEventDispatch.unloaded(field_1687);
        }
    }

    /** 退出世界回标题：{@code clearLevel} 把 {@code field_1687} 置空前，先为它发 Unload。 */
    @Inject(method = "method_18096(Lnet/minecraft/class_437;)V", at = @At("HEAD"))
    public void unimuteLevelCleared(class_437 screen, CallbackInfo ci) {
        if (field_1687 != null) {
            LevelEventDispatch.unloaded(field_1687);
        }
    }
}
