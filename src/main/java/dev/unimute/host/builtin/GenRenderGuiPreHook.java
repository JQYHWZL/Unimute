package dev.unimute.host.builtin;

import net.minecraft.class_332;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_329")
public final class GenRenderGuiPreHook {

    public GenRenderGuiPreHook() {}

    @Inject(method = "method_1753(Lnet/minecraft/class_332;F)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, float a1, CallbackInfo ci) {
        UnmappedForgeDispatch.fireRenderGuiPre(this, a0, a1);
    }
}
