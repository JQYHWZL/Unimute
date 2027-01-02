package dev.unimute.host.builtin;

import net.minecraft.class_310;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_437")
public final class GenScreenInitPostHook {

    public GenScreenInitPostHook() {}

    @Inject(method = "method_25423(Lnet/minecraft/class_310;II)V", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, int a1, int a2, CallbackInfo ci) {
        UnmappedForgeDispatch.fireScreenInitPost(this);
    }
}
