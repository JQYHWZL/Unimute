package dev.unimute.host.builtin;

import net.minecraft.class_1297;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_1297")
public final class GenEntityMountHook {

    public GenEntityMountHook() {}

    @Inject(method = "method_5873(Lnet/minecraft/class_1297;Z)Z", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, boolean a1, CallbackInfoReturnable<Boolean> cir) {
        UnmappedForgeDispatch.fireEntityMount(this, a0, ((net.minecraft.class_1297)(Object) this).method_5770(), a1);
    }
}
