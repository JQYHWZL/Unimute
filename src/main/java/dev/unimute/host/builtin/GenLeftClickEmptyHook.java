package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_310")
public final class GenLeftClickEmptyHook {

    public GenLeftClickEmptyHook() {}

    @Inject(method = "method_1536()Z", at = @At("HEAD"))
    public void unimuteDispatch(CallbackInfoReturnable<Boolean> cir) {
        UnmappedForgeDispatch.fireLeftClickEmpty(this);
    }
}
