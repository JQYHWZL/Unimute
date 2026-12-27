package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonObject;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import net.minecraft.class_2960;

/**
 * 恒不成立的条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：id 常量 {@code forge:false}、单例 {@code INSTANCE}、私有构造器、
 * {@code test} 恒 {@code false}、{@code toString} 是字面量 {@code false}）。
 *
 * <p><b>已实现</b>：{@link #getID()}、{@link #test(ICondition.IContext)}、{@link #toString()}、
 * 单例 {@link #INSTANCE} 与私有构造器。
 *
 * <p><b>未实现</b>：嵌套的 {@code FalseCondition.Serializer}（JSON 读写），与 {@link TrueCondition} 同理。
 */
public final class FalseCondition implements ICondition {

    public static final FalseCondition INSTANCE = new FalseCondition();

    private static final class_2960 NAME = class_2960.method_60655("forge", "false");

    private FalseCondition() {
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return false;
    }

    @Override
    public String toString() {
        return "false";
    }
    /** 上游 {@code FalseCondition.Serializer}：无字段，读回单例。 */
    public static class Serializer implements IConditionSerializer<FalseCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, FalseCondition value) {
        }

        @Override
        public FalseCondition read(JsonObject json) {
            return FalseCondition.INSTANCE;
        }

        @Override
        public class_2960 getID() {
            return FalseCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/FalseCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/FalseCondition
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.FalseCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.FalseCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
