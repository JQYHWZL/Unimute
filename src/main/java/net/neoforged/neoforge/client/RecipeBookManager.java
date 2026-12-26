package net.neoforged.neoforge.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.neoforge.client.RecipeBookManager}（只承载注入点面引用到的成员）。
 *
 * <p>{@link #getCustomCategoriesOrEmpty}：按配方书类型取模组注册的自定义分类；上游那张表由
 * {@code RegisterRecipeBookCategoriesEvent} 填充，我们还没接那张事件，所以这里恒返回空表。
 */
public final class RecipeBookManager {

    private static final Map<net.minecraft.class_5421, List<net.minecraft.class_314>> TYPE_CATEGORIES = new HashMap<>();

    private RecipeBookManager() {
    }

    public static List getCustomCategoriesOrEmpty(net.minecraft.class_5421 recipeBookType) {
        return TYPE_CATEGORIES.getOrDefault(recipeBookType, List.of());
    }
}
