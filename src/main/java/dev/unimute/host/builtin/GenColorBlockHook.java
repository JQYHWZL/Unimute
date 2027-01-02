package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_324")
public final class GenColorBlockHook {

    public GenColorBlockHook() {}

    @Inject(method = "method_1689()Lnet/minecraft/class_324;", at = @At("RETURN"))
    public void unimuteDispatch(CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.fireColorBlock(cir.getReturnValue());
    }
}
