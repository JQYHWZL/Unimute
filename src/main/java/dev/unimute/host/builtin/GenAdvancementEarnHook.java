package dev.unimute.host.builtin;

import net.minecraft.class_161;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_2985")
public final class GenAdvancementEarnHook {

    public GenAdvancementEarnHook() {}

    @Inject(method = "method_12878(Lnet/minecraft/class_161;Ljava/lang/String;)Z", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, CallbackInfoReturnable<Boolean> cir) {
        UnmappedForgeDispatch.fireAdvancementEarn(this, a0, a1);
    }
}
