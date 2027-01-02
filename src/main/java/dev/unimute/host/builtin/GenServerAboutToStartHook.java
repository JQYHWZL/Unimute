package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_1132")
public final class GenServerAboutToStartHook {

    public GenServerAboutToStartHook() {}

    @Inject(method = "method_3823()Z", at = @At("HEAD"))
    public void unimuteDispatch(CallbackInfoReturnable<Boolean> cir) {
        UnmappedForgeDispatch.fireServerAboutToStart(this);
    }
}
