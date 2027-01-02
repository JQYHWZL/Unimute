package dev.unimute.host.builtin;

import net.minecraft.class_3222;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_3324")
public final class GenPlayerRespawnHook {

    public GenPlayerRespawnHook() {}

    @Inject(method = "method_14556(Lnet/minecraft/class_3222;Z)Lnet/minecraft/class_3222;", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, boolean a1, CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.firePlayerRespawn(a0, a1);
    }
}
