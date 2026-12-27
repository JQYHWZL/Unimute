package net.fabricmc.fabric.impl.tag.convention;

import net.minecraft.class_2960;
import net.minecraft.class_5321;
import net.minecraft.class_6862;
import net.minecraft.class_7924;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code TagRegistration<T>}：把一个注册表键包装成
 * 「按名字造 {@code TagKey}」的工厂（约定标签的 {@code c:*} 与 {@code fabric:*} 两个命名空间）。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——六个静态常量各自绑定 {@code class_7924} 上的注册表键；
 * {@code registerFabric(name)} 造 {@code class_2960.method_60655("fabric", name)}、{@code registerCommon(name)}
 * 造 {@code class_2960.method_60655("c", name)}，都经 {@code class_6862.method_40092(registryKey, id)} 取 TagKey。
 * 这里逐条按上游字节对齐（同一个方法、同一组常量）。
 */
public class TagRegistration<T> {

    public static final TagRegistration<net.minecraft.class_1792> ITEM_TAG_REGISTRATION =
            new TagRegistration<>(class_7924.field_41197);
    public static final TagRegistration<net.minecraft.class_2248> BLOCK_TAG_REGISTRATION =
            new TagRegistration<>(class_7924.field_41254);
    public static final TagRegistration<net.minecraft.class_1959> BIOME_TAG_REGISTRATION =
            new TagRegistration<>(class_7924.field_41236);
    public static final TagRegistration<net.minecraft.class_3611> FLUID_TAG_REGISTRATION =
            new TagRegistration<>(class_7924.field_41270);
    public static final TagRegistration<net.minecraft.class_1299<?>> ENTITY_TYPE_TAG_REGISTRATION =
            new TagRegistration<>(class_7924.field_41266);
    public static final TagRegistration<net.minecraft.class_1887> ENCHANTMENT_TAG_REGISTRATION =
            new TagRegistration<>(class_7924.field_41265);

    private final class_5321<net.minecraft.class_2378<T>> registryKey;

    private TagRegistration(class_5321<net.minecraft.class_2378<T>> registryKey) {
        this.registryKey = registryKey;
    }

    public class_6862<T> registerFabric(String name) {
        return class_6862.method_40092(registryKey, class_2960.method_60655("fabric", name));
    }

    public class_6862<T> registerCommon(String name) {
        return class_6862.method_40092(registryKey, class_2960.method_60655("c", name));
    }
        public net.minecraft.class_6862 registerC(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.tag.convention.TagRegistration#registerC(Ljava/lang/String;)Lnet/minecraft/class_6862;");
        }
}
