package dev.unimute.host.builtin;

import net.minecraft.class_1282;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1309")
public final class GenLivingDamageHook {

    public GenLivingDamageHook() {}

    @Inject(method = "method_6074(Lnet/minecraft/class_1282;F)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, float a1, CallbackInfo ci) {
        UnmappedForgeDispatch.fireLivingDamage(this, a0, a1);
    }
}
