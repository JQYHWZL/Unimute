package dev.unimute.host.builtin;

import net.minecraft.class_1657;
import net.minecraft.class_1799;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_1706")
public final class GenAnvilRepairHook {

    public GenAnvilRepairHook() {}

    @Inject(method = "method_24923(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, Object a1, CallbackInfo ci) {
        UnmappedForgeDispatch.fireAnvilRepair(a0, a1);
    }
}
