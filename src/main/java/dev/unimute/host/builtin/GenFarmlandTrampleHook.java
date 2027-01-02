package dev.unimute.host.builtin;

import net.minecraft.class_1297;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_2680;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_2344")
public final class GenFarmlandTrampleHook {

    public GenFarmlandTrampleHook() {}

    @Inject(method = "method_9554(Lnet/minecraft/class_1937;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;Lnet/minecraft/class_1297;F)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, Object a2, Object a3, float a4, CallbackInfo ci) {
        UnmappedForgeDispatch.fireFarmlandTrample(a0, a1, a2, a3, a4);
    }
}
