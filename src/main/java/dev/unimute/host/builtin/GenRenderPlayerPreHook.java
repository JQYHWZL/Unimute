package dev.unimute.host.builtin;

import net.minecraft.class_1309;
import net.minecraft.class_4587;
import net.minecraft.class_4597;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1007")
public final class GenRenderPlayerPreHook {

    public GenRenderPlayerPreHook() {}

    @Inject(method = "method_4054(Lnet/minecraft/class_1309;FFLnet/minecraft/class_4587;Lnet/minecraft/class_4597;I)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, float a1, float a2, Object a3, Object a4, int a5, CallbackInfo ci) {
        UnmappedForgeDispatch.fireRenderPlayerPre(a0, this, a1, a3, a4, a5);
    }
}
