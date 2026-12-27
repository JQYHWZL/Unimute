package net.fabricmc.fabric.api.resource;

import net.minecraft.class_2960;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code ResourceReloadListenerKeys}：原版资源重载监听器的
 * 标识符常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——10 个 {@code class_2960} 常量，每个取自
 * {@code <clinit>} 里 {@code class_2960.method_60654("minecraft:<name>")} 的字面量。
 */
public final class ResourceReloadListenerKeys {

    public static final class_2960 SOUNDS = class_2960.method_60654("minecraft:sounds");
    public static final class_2960 FONTS = class_2960.method_60654("minecraft:fonts");
    public static final class_2960 MODELS = class_2960.method_60654("minecraft:models");
    public static final class_2960 LANGUAGES = class_2960.method_60654("minecraft:languages");
    public static final class_2960 TEXTURES = class_2960.method_60654("minecraft:textures");
    public static final class_2960 TAGS = class_2960.method_60654("minecraft:tags");
    public static final class_2960 RECIPES = class_2960.method_60654("minecraft:recipes");
    public static final class_2960 ADVANCEMENTS = class_2960.method_60654("minecraft:advancements");
    public static final class_2960 FUNCTIONS = class_2960.method_60654("minecraft:functions");
    public static final class_2960 LOOT_TABLES = class_2960.method_60654("minecraft:loot_tables");

    private ResourceReloadListenerKeys() {
    }
}
