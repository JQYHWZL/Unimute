package dev.unimute.host.builtin;

import net.minecraft.class_1657;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1303")
public final class GenPickupXpHook {

    public GenPickupXpHook() {}

    @Inject(method = "method_5694(Lnet/minecraft/class_1657;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, CallbackInfo ci) {
        UnmappedForgeDispatch.firePickupXp(this, a0);
    }
}
