package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_310")
public final class GenRightClickEmptyHook {

    public GenRightClickEmptyHook() {}

    @Inject(method = "method_1583()V", at = @At("HEAD"))
    public void unimuteDispatch(CallbackInfo ci) {
        UnmappedForgeDispatch.fireRightClickEmpty(this);
    }
}
