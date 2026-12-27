package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonObject;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import net.minecraft.class_2960;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 「这个物品 id 在注册表里存在」的条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28}
 * 里同名类；{@code javap -p -c} 对齐：id 常量 {@code forge:item_exists}、三个构造器
 * {@code (String)} / {@code (String, String)} / {@code (ResourceLocation)}、
 * {@code test} 走 {@code ForgeRegistries.ITEMS.containsKey}、{@code toString} 是
 * {@code item_exists(<id>)}）。
 *
 * <p><b>已实现</b>：三个构造器（前两个按上游把字符串包成 {@code ResourceLocation}）、
 * {@link #getID()}、{@link #test(ICondition.IContext)}、{@link #toString()}。
 *
 * <p><b>查的是 Forge 注册表、不是原版 {@code BuiltInRegistries}</b>：上游就是查
 * {@code ForgeRegistries.ITEMS}，模组注册的物品也算「存在」；换成原版表会把模组物品判成不存在，
 * 于是带这条条件的配方被静默跳过。
 *
 * <p><b>未实现</b>：嵌套的 {@code ItemExistsCondition.Serializer}（JSON 读写，缺口表里独立一条）。
 */
public class ItemExistsCondition implements ICondition {

    private static final class_2960 NAME = class_2960.method_60655("forge", "item_exists");

    private final class_2960 item;

    public ItemExistsCondition(String item) {
        this(class_2960.method_60654(item));
    }

    public ItemExistsCondition(String namespace, String item) {
        this(class_2960.method_60655(namespace, item));
    }

    public ItemExistsCondition(class_2960 item) {
        this.item = item;
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return ForgeRegistries.ITEMS.containsKey(item);
    }

    @Override
    public String toString() {
        return "item_exists(" + item + ")";
    }
    /** 上游 {@code ItemExistsCondition.Serializer}：{@code item} 字段。 */
    public static class Serializer implements IConditionSerializer<ItemExistsCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, ItemExistsCondition value) {
            json.addProperty("item", value.item.toString());
        }

        @Override
        public ItemExistsCondition read(JsonObject json) {
            return new ItemExistsCondition(class_2960.method_60654(class_3518.method_15265(json, "item")));
        }

        @Override
        public class_2960 getID() {
            return ItemExistsCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/ItemExistsCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/ItemExistsCondition
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ItemExistsCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ItemExistsCondition#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ItemExistsCondition#hashCode()I");
    }
    public net.minecraft.class_2960 item() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ItemExistsCondition#item()Lnet/minecraft/class_2960;");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ItemExistsCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
