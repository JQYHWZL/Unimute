package dev.unimute.host.builtin;

import net.minecraft.class_1088;
import net.minecraft.class_3695;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_1092")
public final class GenModifyBakingResultHook {

    public GenModifyBakingResultHook() {}

    @Inject(method = "method_45883(Lnet/minecraft/class_3695;Ljava/util/Map;Lnet/minecraft/class_1088;)Lnet/minecraft/class_1092$class_7779;", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, Object a2, CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.fireModifyBakingResult(a0, a1, a2);
    }
}
