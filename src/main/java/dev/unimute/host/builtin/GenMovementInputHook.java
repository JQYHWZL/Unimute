package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_746")
public final class GenMovementInputHook {

    public GenMovementInputHook() {}

    @Inject(method = "method_6007()V", at = @At("HEAD"))
    public void unimuteDispatch(CallbackInfo ci) {
        UnmappedForgeDispatch.fireMovementInputUpdate(this, ((net.minecraft.class_746)(Object) this).field_3913);
    }
}
