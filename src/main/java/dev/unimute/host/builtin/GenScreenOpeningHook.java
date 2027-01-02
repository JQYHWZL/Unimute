package dev.unimute.host.builtin;

import net.minecraft.class_437;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.class_310")
public final class GenScreenOpeningHook {

    public GenScreenOpeningHook() {}

    @Inject(method = "method_1507(Lnet/minecraft/class_437;)V", at = @At("HEAD"))
    public void unimuteDispatch(Object a0, CallbackInfo ci) {
        UnmappedForgeDispatch.fireScreenOpening(((net.minecraft.class_310)(Object)this).field_1755, a0);
    }
}
