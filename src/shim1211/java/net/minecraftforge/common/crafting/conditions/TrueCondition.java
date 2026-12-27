package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonObject;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import net.minecraft.class_2960;

/**
 * 恒成立的条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：id 常量 {@code forge:true}、单例 {@code INSTANCE}、私有构造器、
 * {@code test} 恒 {@code true}、{@code toString} 是字面量 {@code true}）。
 *
 * <p><b>已实现</b>：{@link #getID()}、{@link #test(ICondition.IContext)}、{@link #toString()}、
 * 单例 {@link #INSTANCE} 与私有构造器。
 *
 * <p><b>未实现</b>：嵌套的 {@code TrueCondition.Serializer}（JSON 读写）。它在缺口表里是独立一条，
 * 没写它不影响本类：本类是只读的条件对象，条件求值不需要序列化器。
 */
public final class TrueCondition implements ICondition {

    public static final TrueCondition INSTANCE = new TrueCondition();

    private static final class_2960 NAME = class_2960.method_60655("forge", "true");

    private TrueCondition() {
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return true;
    }

    @Override
    public String toString() {
        return "true";
    }
    /** 上游 {@code TrueCondition.Serializer}：无字段，读回单例。 */
    public static class Serializer implements IConditionSerializer<TrueCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, TrueCondition value) {
        }

        @Override
        public TrueCondition read(JsonObject json) {
            return TrueCondition.INSTANCE;
        }

        @Override
        public class_2960 getID() {
            return TrueCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/TrueCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/TrueCondition
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TrueCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TrueCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
