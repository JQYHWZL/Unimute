package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_3222")
public final class GenContainerCloseHook {

    public GenContainerCloseHook() {}

    @Inject(method = "method_14247()V", at = @At("HEAD"))
    public void unimuteDispatch(CallbackInfo ci) {
        UnmappedForgeDispatch.fireContainerClose(this);
    }
}
