package net.fabricmc.fabric.api.tag.convention.v1;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code net.fabricmc.fabric.api.tag.convention.v1.ConventionalEntityTypeTags}：
 * 约定标签（{@code c:*} 命名空间）的 {@code TagKey} 常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——每个字段都是
 * {@code TagRegistration.ENTITY_TYPE_TAG_REGISTRATION.registerCommon("<name>")}，字段名与注册名逐条取自 {@code <clinit>}。
 */
public final class ConventionalEntityTypeTags {

    private ConventionalEntityTypeTags() {
    }

    public static final net.minecraft.class_6862<net.minecraft.class_1299<?>> BOSSES = register("bosses");
    public static final net.minecraft.class_6862<net.minecraft.class_1299<?>> MINECARTS = register("minecarts");
    public static final net.minecraft.class_6862<net.minecraft.class_1299<?>> BOATS = register("boats");

    private static net.minecraft.class_6862<net.minecraft.class_1299<?>> register(String name) {
        return net.fabricmc.fabric.impl.tag.convention.TagRegistration.ENTITY_TYPE_TAG_REGISTRATION.registerCommon(name);
    }
}
