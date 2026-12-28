package net.fabricmc.fabric.api.resource;

import net.minecraft.class_2960;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code ResourceReloadListenerKeys}：原版资源重载监听器的
 * 标识符常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——10 个 {@code class_2960} 常量，每个取自
 * {@code <clinit>} 里 {@code new class_2960("minecraft:<name>")} 的字面量。
 */
public final class ResourceReloadListenerKeys {

    public static final class_2960 SOUNDS = new class_2960("minecraft:sounds");
    public static final class_2960 FONTS = new class_2960("minecraft:fonts");
    public static final class_2960 MODELS = new class_2960("minecraft:models");
    public static final class_2960 LANGUAGES = new class_2960("minecraft:languages");
    public static final class_2960 TEXTURES = new class_2960("minecraft:textures");
    public static final class_2960 TAGS = new class_2960("minecraft:tags");
    public static final class_2960 RECIPES = new class_2960("minecraft:recipes");
    public static final class_2960 ADVANCEMENTS = new class_2960("minecraft:advancements");
    public static final class_2960 FUNCTIONS = new class_2960("minecraft:functions");
    public static final class_2960 LOOT_TABLES = new class_2960("minecraft:loot_tables");

    private ResourceReloadListenerKeys() {
    }
}
