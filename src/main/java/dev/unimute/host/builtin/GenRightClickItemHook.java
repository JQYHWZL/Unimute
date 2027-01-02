package dev.unimute.host.builtin;

import net.minecraft.class_1268;
import net.minecraft.class_1657;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.class_636")
public final class GenRightClickItemHook {

    public GenRightClickItemHook() {}

    @Inject(method = "method_41929(Lnet/minecraft/class_1268;Lnet/minecraft/class_1657;Lorg/apache/commons/lang3/mutable/MutableObject;I)Lnet/minecraft/class_2596;", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, Object a2, int a3, CallbackInfoReturnable<Object> cir) {
        UnmappedForgeDispatch.fireRightClickItem(a0, a1, a2, a3);
    }
}
