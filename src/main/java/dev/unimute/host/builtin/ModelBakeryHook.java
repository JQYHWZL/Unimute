package dev.unimute.host.builtin;

import net.minecraft.class_1100;
import net.minecraft.class_2960;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 宿主自有的注入源（{@code owner=HOST source=BUILTIN}）：把「模型装载」这一步暴露给我们。
 *
 * <p>为什么是 {@code ModelBakery#getModel}：Fabric 的模型 API 让模组返回的是**原版**
 * {@code UnbakedModel}（{@code class_1100}），烘成 {@code BakedModel} 是原版 {@code ModelBakery} 的事。
 * 所以我们的模型要被真正渲染，唯一入口是「原版来问某个模型时，我们先把我们的那份交出去」——
 * 这个方法就是那个问句。
 *
 * <p>名字来源（逐条可查，不猜，与 {@link BootstrapHook} 同一做法）：
 *
 * <ul>
 *   <li>类 {@code net.minecraft.client.resources.model.ModelBakery} → 混淆名 {@code fww} →
 *       intermediary {@code net/minecraft/class_1088}（{@code libs/maps/official-mojmap-intermediary-d725f882.tiny:65409}）；</li>
 *   <li>方法 {@code getModel(ResourceLocation)} → {@code method_4726}，描述符
 *       {@code (Lnet/minecraft/class_2960;)Lnet/minecraft/class_1100;}
 *       （{@code libs/maps/mojmap-intermediary-a577a487.tiny}：{@code getModel} 一行）。</li>
 * </ul>
 *
 * <p><b>本阶段只证明「钩子被调用过」</b>：还没有任何 provider 能喂（{@code handled=false}），
 * 所以这里既不取消也不设返回值——原版行为逐字不变。{@code model-bakery-hook invoked …} 这一行是唯一自证，
 * 它在 CI 里出现才算这一阶段做成。
 *
 * <p>不在这里做「模型 id 属于谁」的判断：那是 {@link ModelBakeryInvocations} 的职责，
 * 处理器只负责把这一次调用如实报出去（合进原版类的方法体里能做的事越少越好）。
 */
@Mixin(targets = ModelBakeryHook.TARGET_CLASS)
public final class ModelBakeryHook {

    /** 原版模型烘焙器的 intermediary 名（mojmap {@code ModelBakery}）。 */
    public static final String TARGET_CLASS = "net.minecraft.class_1088";

    /** {@code getModel(ResourceLocation)} 的 intermediary 名。 */
    public static final String GET_MODEL = "method_4726";

    /** 与 {@link #GET_MODEL} 配套的描述符：入参 {@code class_2960}，返回 {@code class_1100}。 */
    public static final String GET_MODEL_DESCRIPTOR = "(Lnet/minecraft/class_2960;)Lnet/minecraft/class_1100;";

    private ModelBakeryHook() {}

    /**
     * 原版每次问「这个模型是什么」时被调用。
     *
     * <p>{@code cancellable} 现在用不到（没有 provider 可喂），但形态先按住：阶段③要在这里
     * {@code cir.setReturnValue(...)} 交回我们的 {@code UnbakedModel}，那时才不必再动注入点。
     * 声明成 {@code static} 是因为目标是实例方法上的 HEAD——处理器合进宿主后拿不到 {@code this}，
     * 而这一次调用需要的东西全在形参里。
     */
    @Inject(method = GET_MODEL + GET_MODEL_DESCRIPTOR, at = @At("HEAD"), cancellable = true)
    public static void inject(class_2960 modelLocation, CallbackInfoReturnable<class_1100> cir) {
        ModelBakeryInvocations.record(modelLocation);
    }
}
