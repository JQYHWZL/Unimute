package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1309")
public final class GenLivingKnockBackHook {

    public GenLivingKnockBackHook() {}

    @Inject(method = "method_6005(DDD)V", at = @At("HEAD"))
    public void unimuteDispatch(double a0, double a1, double a2, CallbackInfo ci) {
        UnmappedForgeDispatch.fireLivingKnockBack(this, a0, a1, a2);
    }
}
