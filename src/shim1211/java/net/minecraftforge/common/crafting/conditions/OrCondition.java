package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import net.minecraft.class_2960;

/**
 * 「任一成立」的复合条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：id 常量 {@code forge:or}、变长构造器、{@code test} 是
 * 「遇到第一个真就返回真，全假返回假」、{@code toString} 用 {@code " || "} 串起来）。
 *
 * <p><b>已实现</b>：{@link #OrCondition(ICondition...)} 的空表校验（上游原文
 * {@code IllegalArgumentException("Values must not be empty")}）、{@link #getID()}、
 * {@link #test(ICondition.IContext)}、{@link #toString()}。
 *
 * <p><b>未实现</b>：嵌套的 {@code OrCondition.Serializer}（JSON 读写，缺口表里独立一条）。
 */
public class OrCondition implements ICondition {

    private static final class_2960 NAME = class_2960.method_60655("forge", "or");

    private final ICondition[] children;

    public OrCondition(ICondition... values) {
        if (values == null || values.length == 0) {
            throw new IllegalArgumentException("Values must not be empty");
        }
        this.children = values;
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        for (ICondition child : children) {
            if (child.test(context)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < children.length; i++) {
            if (i > 0) {
                out.append(" || ");
            }
            out.append(children[i]);
        }
        return out.toString();
    }
    /** 上游 {@code OrCondition.Serializer}：{@code values} 数组，语义与 And 的序列化器同形。 */
    public static class Serializer implements IConditionSerializer<OrCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, OrCondition value) {
            JsonArray values = new JsonArray();
            for (ICondition child : value.children) {
                values.add(CraftingHelper.serialize(child));
            }
            json.add("values", values);
        }

        @Override
        public OrCondition read(JsonObject json) {
            List<ICondition> children = new ArrayList<>();
            for (JsonElement j : class_3518.method_15261(json, "values")) {
                if (!j.isJsonObject()) {
                    throw new JsonSyntaxException("Or condition values must be an array of JsonObjects");
                }
                children.add(CraftingHelper.getCondition(j.getAsJsonObject()));
            }
            return new OrCondition(children.toArray(new ICondition[children.size()]));
        }

        @Override
        public class_2960 getID() {
            return OrCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/OrCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/OrCondition
    public OrCondition(java.util.List a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.OrCondition#<init>(Ljava/util/List;)V");
    }
    public java.util.List children() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.OrCondition#children()Ljava/util/List;");
    }
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.OrCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.OrCondition#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.OrCondition#hashCode()I");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.OrCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
