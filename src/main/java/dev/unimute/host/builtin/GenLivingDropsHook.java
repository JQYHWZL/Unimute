package dev.unimute.host.builtin;

import net.minecraft.class_1282;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1309")
public final class GenLivingDropsHook {

    public GenLivingDropsHook() {}

    @Inject(method = "method_16080(Lnet/minecraft/class_1282;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, CallbackInfo ci) {
        UnmappedForgeDispatch.fireLivingDrops(this, a0);
    }
}
