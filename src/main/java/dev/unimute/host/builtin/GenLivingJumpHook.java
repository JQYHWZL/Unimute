package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1309")
public final class GenLivingJumpHook {

    public GenLivingJumpHook() {}

    @Inject(method = "method_6043()V", at = @At("HEAD"))
    public void unimuteDispatch(CallbackInfo ci) {
        UnmappedForgeDispatch.fireLivingJump(this);
    }
}
