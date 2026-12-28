package net.fabricmc.fabric.api.tag.convention.v1;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code net.fabricmc.fabric.api.tag.convention.v1.ConventionalFluidTags}：
 * 约定标签（{@code c:*} 命名空间）的 {@code TagKey} 常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——每个字段都是
 * {@code TagRegistration.FLUID_TAG_REGISTRATION.registerCommon("<name>")}，字段名与注册名逐条取自 {@code <clinit>}。
 */
public final class ConventionalFluidTags {

    private ConventionalFluidTags() {
    }

    public static final net.minecraft.class_6862<net.minecraft.class_3611> LAVA = register("lava");
    public static final net.minecraft.class_6862<net.minecraft.class_3611> WATER = register("water");
    public static final net.minecraft.class_6862<net.minecraft.class_3611> MILK = register("milk");
    public static final net.minecraft.class_6862<net.minecraft.class_3611> HONEY = register("honey");

    private static net.minecraft.class_6862<net.minecraft.class_3611> register(String name) {
        return net.fabricmc.fabric.impl.tag.convention.TagRegistration.FLUID_TAG_REGISTRATION.registerCommon(name);
    }
}
