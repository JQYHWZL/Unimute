package dev.unimute.host.builtin;

import net.minecraft.class_332;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_329")
public final class GenRenderGuiPostHook {

    public GenRenderGuiPostHook() {}

    @Inject(method = "method_1753(Lnet/minecraft/class_332;F)V", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, float a1, CallbackInfo ci) {
        UnmappedForgeDispatch.fireRenderGuiPost(this, a0, a1);
    }
}
