package dev.unimute.host.builtin;

import net.minecraft.class_437;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_309")
public final class GenScreenKeyRelPostHook {

    public GenScreenKeyRelPostHook() {}

    @Inject(method = "method_1454(ILnet/minecraft/class_437;[ZIII)V", at = @At("RETURN"))
    public void unimuteDispatch(int a0, Object a1, Object a2, int a3, int a4, int a5, CallbackInfo ci) {
        UnmappedForgeDispatch.fireScreenKeyRelPost(a0, a1, a2, a3, a4, a5);
    }
}
