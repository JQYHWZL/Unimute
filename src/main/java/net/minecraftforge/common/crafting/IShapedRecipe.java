package net.minecraftforge.common.crafting;

import net.minecraft.class_1263;
import net.minecraft.class_1860;
import net.minecraft.class_1869;

/**
 * 有宽高的有序配方（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名接口）。
 *
 * <p>形状：{@code extends Recipe<T>}，只加两个访问器 {@link #getRecipeWidth()}、{@link #getRecipeHeight()}。
 * 模组用它把「3×3 里占 2×2」这类摆放信息给到配方书/JEI，所以这两个数字必须来自配方自己，
 * 不能由我们按格子数猜。
 *
 * <p><b>为什么是 {@code default}</b>：本接口被注入 {@code net.minecraft.class_1869}（{@code ShapedRecipe}）。
 * 上游 {@code ShapedRecipe} 的这两个方法就是转调原版 {@code getWidth()}/{@code getHeight()}
 * （client jar 反汇编：{@code getRecipeWidth → invokevirtual m_44220_}、{@code getRecipeHeight → m_44221_}，
 * 即 intermediary {@code method_8150}/{@code method_8158}）。原版类字节里没有 {@code getRecipeWidth}
 * 这个**名字**（映射名不同），所以写成 abstract 时模组按 Forge 名字调用会抛 {@code AbstractMethodError}；
 * 委托到原版那两个方法后，数字仍来自配方自身。
 */
public interface IShapedRecipe<T extends class_1263> extends class_1860<T> {

    default int getRecipeWidth() {
        return ((class_1869) this).method_8150();
    }

    default int getRecipeHeight() {
        return ((class_1869) this).method_8158();
    }
}
