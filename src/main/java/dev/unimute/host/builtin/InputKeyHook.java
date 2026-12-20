package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code InputEvent.Key} 的注入点：原版 {@code KeyboardHandler#keyPress}（{@code class_309#method_1466}）的 HEAD。
 *
 * <p><b>为什么是这个方法</b>：Forge 47.4.28 在客户端上把按键事件发在 {@code keyPress} 的入口，
 * 而不是 {@code Minecraft#handleKeybinds}——后者只处理「已绑定的键」，模组要的是**全部按键**
 * （很多模组自己判断键码，不经过原版 {@code KeyMapping}）。上游补丁点由
 * {@code forge-1.20.1-47.4.28-client.jar} 的字节里 {@code InputEvent$Key} 的构造点给出。
 *
 * <p><b>不取消</b>：{@code InputEvent.Key} 上游不可取消，所以这里没有 {@code cancellable = true}——
 * 声明成可取消却又从不取消，就会让「模组以为取消了、原版照跑」这种分叉在字节码层面看不出来。
 *
 * <p>名字来源（逐条可查）：{@code libs/maps/official-mojmap-intermediary-d725f882.tiny} 里
 * {@code c enm net/minecraft/client/KeyboardHandler net/minecraft/class_309} 下的
 * {@code m (JIIII)V a keyPress method_1466}；描述符再由
 * {@code javap -p -s net.minecraft.class_309} 复核（{@code descriptor: (JIIII)V}）。
 */
@Mixin(targets = "net.minecraft.class_309")
public final class InputKeyHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public InputKeyHook() {}

    @Inject(method = "method_1466(JIIII)V", at = @At("HEAD"))
    public void unimuteKeyPress(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        InputKeyDispatch.key(window, key, scanCode, action, modifiers);
    }
}
