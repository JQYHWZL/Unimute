package net.fabricmc.fabric.api.tag.convention.v1;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code net.fabricmc.fabric.api.tag.convention.v1.ConventionalEnchantmentTags}：
 * 约定标签（{@code c:*} 命名空间）的 {@code TagKey} 常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——每个字段都是
 * {@code TagRegistration.ENCHANTMENT_TAG_REGISTRATION.registerCommon("<name>")}，字段名与注册名逐条取自 {@code <clinit>}。
 */
public final class ConventionalEnchantmentTags {

    private ConventionalEnchantmentTags() {
    }

    public static final net.minecraft.class_6862<net.minecraft.class_1887> INCREASES_BLOCK_DROPS = register("fortune");
    public static final net.minecraft.class_6862<net.minecraft.class_1887> INCREASES_ENTITY_DROPS = register("looting");
    public static final net.minecraft.class_6862<net.minecraft.class_1887> WEAPON_DAMAGE_ENHANCEMENT = register("weapon_damage_enhancement");
    public static final net.minecraft.class_6862<net.minecraft.class_1887> ENTITY_MOVEMENT_ENHANCEMENT = register("entity_movement_enhancement");
    public static final net.minecraft.class_6862<net.minecraft.class_1887> ENTITY_DEFENSE_ENHANCEMENT = register("entity_defense_enhancement");

    private static net.minecraft.class_6862<net.minecraft.class_1887> register(String name) {
        return net.fabricmc.fabric.impl.tag.convention.TagRegistration.ENCHANTMENT_TAG_REGISTRATION.registerCommon(name);
    }
}
