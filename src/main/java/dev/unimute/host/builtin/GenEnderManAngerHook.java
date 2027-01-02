package dev.unimute.host.builtin;

import net.minecraft.class_1657;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_1560")
public final class GenEnderManAngerHook {

    public GenEnderManAngerHook() {}

    @Inject(method = "method_7026(Lnet/minecraft/class_1657;)Z", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, CallbackInfoReturnable<Boolean> cir) {
        UnmappedForgeDispatch.fireEnderManAnger(this, a0);
    }
}
