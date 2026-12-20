package com.example.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 豪放写法样本：成员上标 {@code @Dynamic}，意思是「这个成员不是混进目标类的，是运行期别人加上去的」。
 *
 * <p>上游语义：{@code @Dynamic} 只是<b>声明</b>（告诉混淆器与校验器「别要求它在目标类里存在」），
 * 不改变注入行为。我们不认识它时正确做法是「照常注入 + 留一行痕迹」，不是拒装整个制品。
 */
@Mixin(MinecraftClient.class)
public class BoldDynamicMixin {

    @Dynamic
    @Inject(method = "tick", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
    public void onTick(CallbackInfo info) {}
}
