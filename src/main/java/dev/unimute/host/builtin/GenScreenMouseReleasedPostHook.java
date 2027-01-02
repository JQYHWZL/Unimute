package dev.unimute.host.builtin;

import net.minecraft.class_437;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_312")
public final class GenScreenMouseReleasedPostHook {

    public GenScreenMouseReleasedPostHook() {}

    @Inject(method = "method_1605([ZLnet/minecraft/class_437;DDI)V", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, Object a1, double a2, double a3, int a4, CallbackInfo ci) {
        UnmappedForgeDispatch.fireScreenMouseReleasedPost(a0, a1, a2, a3, a4);
    }
}
