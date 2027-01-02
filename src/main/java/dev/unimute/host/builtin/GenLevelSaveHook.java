package dev.unimute.host.builtin;

import net.minecraft.class_3536;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_3218")
public final class GenLevelSaveHook {

    public GenLevelSaveHook() {}

    @Inject(method = "method_14176(Lnet/minecraft/class_3536;ZZ)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, boolean a1, boolean a2, CallbackInfo ci) {
        UnmappedForgeDispatch.fireLevelSave(this);
    }
}
