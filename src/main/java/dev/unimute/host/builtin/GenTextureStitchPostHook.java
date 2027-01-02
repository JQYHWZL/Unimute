package dev.unimute.host.builtin;

import net.minecraft.class_7766.class_7767;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1059")
public final class GenTextureStitchPostHook {

    public GenTextureStitchPostHook() {}

    @Inject(method = "method_45848(Lnet/minecraft/class_7766$class_7767;)V", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, CallbackInfo ci) {
        UnmappedForgeDispatch.fireTextureStitchPost(this);
    }
}
