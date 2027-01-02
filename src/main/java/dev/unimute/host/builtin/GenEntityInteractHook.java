package dev.unimute.host.builtin;

import net.minecraft.class_1268;
import net.minecraft.class_1297;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_1657")
public final class GenEntityInteractHook {

    public GenEntityInteractHook() {}

    @Inject(method = "method_7287(Lnet/minecraft/class_1297;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1269;", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.fireEntityInteract(this, a0, a1);
    }
}
