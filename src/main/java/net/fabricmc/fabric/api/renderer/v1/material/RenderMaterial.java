package net.fabricmc.fabric.api.renderer.v1.material;

import net.minecraft.class_2960;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/material/RenderMaterial
 *
 * <p>材质（上游同名接口）：一个不可变、线程安全的「四边形渲染属性令牌」。
 *
 * <p>逐成员：
 * <ul>
 *   <li>{@code MATERIAL_STANDARD}：实现，`fabric:standard`（上游就是 `new Identifier("fabric","standard")`）。</li>
 *   <li>{@link #spriteDepth()}：实现，上游 default 直接返回 1（「别用，永远返回 1」）。</li>
 * </ul>
 */
public interface RenderMaterial extends MaterialView {

    net.minecraft.class_2960 MATERIAL_STANDARD = new net.minecraft.class_2960("fabric", "standard");

    /** 上游注释：{@code Do not use. Always returns 1.} */
    default int spriteDepth() {
        return 1;
    }
}
