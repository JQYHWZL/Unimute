package dev.unimute.host.builtin;

import net.minecraft.class_2535;
import net.minecraft.class_3222;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_3324")
public final class GenDatapackSyncHook {

    public GenDatapackSyncHook() {}

    @Inject(method = "method_14570(Lnet/minecraft/class_2535;Lnet/minecraft/class_3222;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, CallbackInfo ci) {
        UnmappedForgeDispatch.fireDatapackSync(this, a1);
    }
}
