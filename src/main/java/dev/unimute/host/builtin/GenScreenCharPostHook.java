package dev.unimute.host.builtin;

import net.minecraft.class_364;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_309")
public final class GenScreenCharPostHook {

    public GenScreenCharPostHook() {}

    @Inject(method = "method_1473(Lnet/minecraft/class_364;CI)V", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, char a1, int a2, CallbackInfo ci) {
        UnmappedForgeDispatch.fireScreenCharPost(a0, a1, a2);
    }
}
