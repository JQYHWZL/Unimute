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
 * 「全部成立」的复合条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：id 常量 {@code forge:and}、变长构造器、{@code test} 是
 * 「遇到第一个假就返回假，全真返回真」、{@code toString} 用 {@code " && "} 串起来）。
 *
 * <p><b>已实现</b>：{@link #AndCondition(ICondition...)} 的空表校验（上游原文
 * {@code IllegalArgumentException("Values must not be empty")}，{@code null} 与零长度都算）、
 * {@link #getID()}、{@link #test(ICondition.IContext)}、{@link #toString()}。
 *
 * <p>上游的 {@code toString} 用 guava 的 {@code Joiner.on(" && ")}；这里用同样的分隔符手工拼，
 * 输出逐字相同，但垫片不引入一个只为拼字符串的依赖。
 *
 * <p><b>未实现</b>：嵌套的 {@code AndCondition.Serializer}（JSON 读写，缺口表里独立一条）。
 */
public class AndCondition implements ICondition {

    private static final class_2960 NAME = class_2960.method_60655("forge", "and");

    private final ICondition[] children;

    public AndCondition(ICondition... values) {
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
            if (!child.test(context)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < children.length; i++) {
            if (i > 0) {
                out.append(" && ");
            }
            out.append(children[i]);
        }
        return out.toString();
    }
    /** 上游 {@code AndCondition.Serializer}：{@code values} 数组逐项走 {@link CraftingHelper} 的读写。 */
    public static class Serializer implements IConditionSerializer<AndCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, AndCondition value) {
            JsonArray values = new JsonArray();
            for (ICondition child : value.children) {
                values.add(CraftingHelper.serialize(child));
            }
            json.add("values", values);
        }

        @Override
        public AndCondition read(JsonObject json) {
            List<ICondition> children = new ArrayList<>();
            for (JsonElement j : class_3518.method_15261(json, "values")) {
                if (!j.isJsonObject()) {
                    throw new JsonSyntaxException("And condition values must be an array of JsonObjects");
                }
                children.add(CraftingHelper.getCondition(j.getAsJsonObject()));
            }
            return new AndCondition(children.toArray(new ICondition[children.size()]));
        }

        @Override
        public class_2960 getID() {
            return AndCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/AndCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/AndCondition
    public AndCondition(java.util.List a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.AndCondition#<init>(Ljava/util/List;)V");
    }
    public java.util.List children() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.AndCondition#children()Ljava/util/List;");
    }
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.AndCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.AndCondition#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.AndCondition#hashCode()I");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.AndCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
