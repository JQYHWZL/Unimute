package com.example.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 豪放写法样本：同一个 mixin 里 {@code @Shadow}（读宿主状态）与 {@code @Unique}（我们自己的新增成员）混用。
 *
 * <p>这是 Mixin 上游明确定义的合法组合：{@code @Shadow} 声明「目标类里已有这个成员」，
 * {@code @Unique} 声明「这个名字不会与目标类或别的 mixin 冲突，冲突时给我改名」。两者不互斥。
 * 「我们不支持这种组合」不许变成「这个写法不能装」。
 */
@Mixin(MinecraftClient.class)
public class BoldUniqueShadowMixin {

    @Shadow
    private static MinecraftClient instance;

    @Unique
    private int unimute$cache;

    @Inject(method = "tick", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
    public void onTick(CallbackInfo info) {
        this.unimute$cache = this.unimute$cache + 1;
        instance.hashCode();
    }
}
