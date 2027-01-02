package dev.unimute.host.builtin;

import net.minecraft.class_1282;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_1657")
public final class GenPlayerFlyableFallHook {

    public GenPlayerFlyableFallHook() {}

    @Inject(method = "method_5747(FFLnet/minecraft/class_1282;)Z", at = @At("HEAD"))
    public void unimuteDispatch(float a0, float a1, Object a2, CallbackInfoReturnable<Boolean> cir) {
        UnmappedForgeDispatch.firePlayerFlyableFall(this, a0, a1);
    }
}
