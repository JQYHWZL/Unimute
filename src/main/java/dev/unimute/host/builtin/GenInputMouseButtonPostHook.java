package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_312")
public final class GenInputMouseButtonPostHook {

    public GenInputMouseButtonPostHook() {}

    @Inject(method = "method_1601(JIII)V", at = @At("RETURN"))
    public void unimuteDispatch(long a0, int a1, int a2, int a3, CallbackInfo ci) {
        UnmappedForgeDispatch.fireInputMouseButtonPost(a0, a1, a2, a3);
    }
}
