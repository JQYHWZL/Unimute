package dev.unimute.host.builtin;

import net.minecraft.class_5568;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 实体进入世界的注入点：原版 {@code PersistentEntitySectionManager#addEntity}
 * （{@code class_5579#method_31820(Lnet/minecraft/class_5568;Z)Z}）的 HEAD。
 *
 * <p>取消语义按上游：被取消时返回 {@code false}——这次实体既不进实体表也不进区块，而不是「发了事件照旧加」。
 * 描述符 {@code (Lnet/minecraft/class_5568;Z)Z} 由 {@code javap -p -s net.minecraft.class_5579} 复核，
 * 形参在源码里是泛型 {@code T}（擦除为 {@code EntityAccess}），所以处理器签名必须写擦除后的类型，
 * 写 {@code class_1297} 会与字节码对不上、注入按「零匹配」记录。
 */
@Mixin(targets = "net.minecraft.class_5579")
public final class EntityJoinLevelHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public EntityJoinLevelHook() {}

    @Inject(method = "method_31820(Lnet/minecraft/class_5568;Z)Z", at = @At("HEAD"), cancellable = true)
    public void unimuteAddEntity(class_5568 access, boolean loadedFromDisk,
            CallbackInfoReturnable<Boolean> cir) {
        if (EntityJoinLevelDispatch.shouldSkipAdd(access, loadedFromDisk)) {
            cir.setReturnValue(false);
        }
    }
}
