package dev.unimute.host.builtin;

import net.minecraft.class_1113;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1140")
public final class GenPlaySoundHook {

    public GenPlaySoundHook() {}

    @Inject(method = "method_4854(Lnet/minecraft/class_1113;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, CallbackInfo ci) {
        UnmappedForgeDispatch.firePlaySound(this, a0);
    }
}
