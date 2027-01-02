package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_742")
public final class GenComputeFovHook {

    public GenComputeFovHook() {}

    @Inject(method = "method_3118()F", at = @At("RETURN"), cancellable = true)
    public void unimuteDispatch(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(UnmappedForgeDispatch.fireComputeFov((Object) this, cir.getReturnValueF()));
    }
}
