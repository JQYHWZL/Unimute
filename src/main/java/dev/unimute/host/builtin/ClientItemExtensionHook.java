package dev.unimute.host.builtin;

import net.minecraft.class_1087;
import net.minecraft.class_1799;
import net.minecraft.class_4587;
import net.minecraft.class_4597;
import net.minecraft.class_811;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 宿主自有的注入源（{@code owner=HOST source=BUILTIN}）：把原版物品渲染的入口暴露给
 * {@link ClientItemExtensionDispatch}，让 {@code IClientItemExtensions} 一族的接口注入面**真的被调用**。
 *
 * <p><b>为什么是这里</b>：上游 Forge 把 {@code IClientItemExtensions.of(stack).getCustomRenderer()}
 * 插在 {@code ItemRenderer#render} 的开头——那是每一次物品渲染（GUI、掉落物、手持）都会走到的唯一入口。
 * 交互界面与实体手持最终都汇到这里，所以只需要这一个落点。
 *
 * <p>名字来源（逐条可查，不猜）：
 *
 * <ul>
 *   <li>类 {@code net.minecraft.client.renderer.entity.ItemRenderer} → intermediary {@code net/minecraft/class_918}
 *       （{@code libs/minecraft-1.20.1-intermediary.jar}）；</li>
 *   <li>方法 {@code render(ItemStack, ItemDisplayContext, boolean, PoseStack, MultiBufferSource, int, int, BakedModel)V}
 *       → {@code method_23179}，描述符
 *       {@code (Lnet/minecraft/class_1799;Lnet/minecraft/class_811;ZLnet/minecraft/class_4587;Lnet/minecraft/class_4597;IILnet/minecraft/class_1087;)V}
 *       （{@code javap -p -s} 复核）。</li>
 * </ul>
 *
 * <p><b>取消语义</b>：模组交出了自己的渲染器（且不是原版那一个）时，处理器
 * {@code ci.cancel()} 掉原版那套画法——与上游一致：一件事只由一方画，不叠两层。
 * 所以 {@code @Inject} 必须声明 {@code cancellable = true}（{@code BuiltinHookCancellableDeclaredTest} 会静态核对）。
 */
@Mixin(targets = "net.minecraft.class_918")
public final class ClientItemExtensionHook {

    /** 原版物品渲染器的 intermediary 名。 */
    public static final String TARGET_CLASS = "net.minecraft.class_918";

    /** {@code ItemRenderer#render} 的 intermediary 名。 */
    public static final String RENDER = "method_23179";

    /** {@link #RENDER} 的完整描述符（与 {@code javap -p -s} 的输出逐字一致）。 */
    public static final String RENDER_DESCRIPTOR =
            "(Lnet/minecraft/class_1799;Lnet/minecraft/class_811;ZLnet/minecraft/class_4587;"
                    + "Lnet/minecraft/class_4597;IILnet/minecraft/class_1087;)V";

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ClientItemExtensionHook() {}

    @Inject(method = RENDER + RENDER_DESCRIPTOR, at = @At("HEAD"), cancellable = true)
    public void unimuteClientItemExtensions(class_1799 stack, class_811 displayContext, boolean leftHand,
            class_4587 poseStack, class_4597 buffer, int light, int overlay, class_1087 model,
            CallbackInfo ci) {
        if (ClientItemExtensionDispatch.render(stack, displayContext, poseStack, buffer, light, overlay)) {
            ci.cancel();
        }
    }
}
