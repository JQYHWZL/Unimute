package dev.unimute.host.builtin;

import net.minecraft.class_332;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_437")
public final class GenScreenRenderPostHook {

    public GenScreenRenderPostHook() {}

    @Inject(method = "method_25394(Lnet/minecraft/class_332;IIF)V", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, int a1, int a2, float a3, CallbackInfo ci) {
        UnmappedForgeDispatch.fireScreenRenderPost(this, a0, a1, a2, a3);
    }
}
