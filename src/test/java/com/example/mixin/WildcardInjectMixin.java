package com.example.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

/**
 * 通配选择器样本：{@code method = "tick*"} 是 Mixin 的前缀通配（合法语法，命中同前缀全部方法）。
 * 配合 refmap 里的原样键（{@code "tick*"}）用来钉「refmap 命中后的承载形态」：
 * 上游 {@code MemberInfo.parse} 先经 {@code ReferenceMapper.remap} 整串替换再取量词，
 * 所以表值（代表落点）就是运行期事实，转换器要照表承载而不是记通配缺口。
 */
@Mixin(MinecraftClient.class)
public class WildcardInjectMixin {
    @Inject(method = "tick*", at = @At("HEAD"))
    public void onTick() {}
}
