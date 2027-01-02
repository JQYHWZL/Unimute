package dev.unimute.host.builtin;

import net.minecraft.class_324;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_325")
public final class GenColorItemHook {

    public GenColorItemHook() {}

    @Inject(method = "method_1706(Lnet/minecraft/class_324;)Lnet/minecraft/class_325;", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.fireColorItem(this, a0);
    }
}
