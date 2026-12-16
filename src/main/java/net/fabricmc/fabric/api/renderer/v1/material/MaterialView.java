package net.fabricmc.fabric.api.renderer.v1.material;

import net.fabricmc.fabric.api.util.TriState;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/material/MaterialView
 *
 * <p>材质属性只读面（上游同名接口）。上游注释里说得很清楚：**取值不必与设置时完全一致**，
 * 渲染器可以给一个「足够代表」的值，所以这里只是声明——具体答案来自实现方。
 *
 * <p>已实现：六个 getter 的声明。未实现成员：无（接口，谁实现谁答）。
 */
public interface MaterialView {

    BlendMode blendMode();

    boolean disableColorIndex();

    boolean emissive();

    boolean disableDiffuse();

    TriState ambientOcclusion();

    TriState glint();
}
