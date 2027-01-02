package dev.unimute.host.builtin;

import net.minecraft.class_3908;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_3222")
public final class GenContainerOpenHook {

    public GenContainerOpenHook() {}

    @Inject(method = "method_17355(Lnet/minecraft/class_3908;)Ljava/util/OptionalInt;", at = @At("RETURN"))
    public void unimuteDispatch(Object a0, CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.fireContainerOpen(this);
    }
}
