package dev.unimute.host.builtin;

import net.minecraft.class_1297;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1657")
public final class GenAttackEntityHook {

    public GenAttackEntityHook() {}

    @Inject(method = "method_7324(Lnet/minecraft/class_1297;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, CallbackInfo ci) {
        UnmappedForgeDispatch.fireAttackEntity(this, a0);
    }
}
