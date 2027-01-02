package dev.unimute.host.builtin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_2170")
public final class GenCommandEventHook {

    public GenCommandEventHook() {}

    @Inject(method = "method_9249(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)I", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, CallbackInfoReturnable<Integer> cir) {
        UnmappedForgeDispatch.fireCommandEvent(a0, a1);
    }
}
