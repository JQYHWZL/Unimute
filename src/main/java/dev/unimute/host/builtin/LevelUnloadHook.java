package dev.unimute.host.builtin;

import net.minecraft.class_638;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code LevelEvent.Unload} 的派发点：原版 {@code Minecraft#setLevel(ClientLevel)}（{@code class_310#method_1481}）
 * 的 HEAD。
 *
 * <p><b>为什么是 HEAD</b>：上游 Forge 47.4.28 在 {@code setLevel} 一进来就为<b>旧关卡</b>发 Unload，
 * 然后才换上新关卡——模组的「按维度缓存」必须在旧关卡还活着时被通知清理。HEAD 时 {@code field_1687}
 * 仍指向旧关卡，正是上游取的那个对象。
 *
 * <p><b>字节级证据（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net.minecraft.client.Minecraft.class}，{@code setLevel}）</b>：
 * {@code 0: aload_0; 1: getfield this.level; 4: ifnull 27; 7: getstatic MinecraftForge.EVENT_BUS;
 * 10: new LevelEvent$Unload; 14: aload_0; 15: getfield this.level; 18: invokespecial
 * LevelEvent$Unload.<init>:(LLevelAccessor;)V; 21: invokeinterface post; 26: pop}——即「旧关卡非空才发」。
 *
 * <p><b>名字来源</b>：{@code libs/maps/mojmap-intermediary-a577a487.tiny} 里
 * {@code Minecraft#setLevel(ClientLevel)} → {@code method_1481}；字段 {@code level} → {@code field_1687}，
 * 由 {@code LevelLoadHookAnchorTest} 在编译视图上逐字复核。
 *
 * <p><b>不取消</b>：{@code LevelEvent$Unload} 上游不可取消，所以这里没有 {@code cancellable = true}。
 */
@Mixin(targets = "net.minecraft.class_310")
public final class LevelUnloadHook {

    /** {@code Minecraft#level}：当前客户端关卡；HEAD 时仍是即将被替换的旧关卡。 */
    @Shadow
    private class_638 field_1687;

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public LevelUnloadHook() {}

    @Inject(method = "method_1481(Lnet/minecraft/class_638;)V", at = @At("HEAD"))
    public void unimuteLevelUnloaded(class_638 newLevel, CallbackInfo ci) {
        if (field_1687 != null) {
            LevelEventDispatch.unloaded(field_1687);
        }
    }
}
