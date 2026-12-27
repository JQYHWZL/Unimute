package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonObject;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import net.minecraft.class_2960;

/**
 * 条件取反（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；id 常量
 * {@code forge:not} 与 {@code test} 的实现按 {@code javap -p -c} 对齐）。
 *
 * <p>语义只有一条：{@code !child.test(context)}。上游构造器不校验 {@code child}，
 * 空子条件会在求值时 NPE——那是数据写错，显式崩比「静默当成立」好。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class NotCondition implements ICondition {

    private static final class_2960 NAME = class_2960.method_60655("forge", "not");
    private final ICondition child;

    public NotCondition(ICondition child) {
        this.child = child;
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return !child.test(context);
    }

    @Override
    public String toString() {
        return "not(" + child + ")";
    }
    /** 上游 {@code NotCondition.Serializer}：单个 {@code value} 对象。 */
    public static class Serializer implements IConditionSerializer<NotCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, NotCondition value) {
            json.add("value", CraftingHelper.serialize(value.child));
        }

        @Override
        public NotCondition read(JsonObject json) {
            return new NotCondition(CraftingHelper.getCondition(class_3518.method_15296(json, "value")));
        }

        @Override
        public class_2960 getID() {
            return NotCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/NotCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/NotCondition
    public net.minecraftforge.common.crafting.conditions.ICondition child() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.NotCondition#child()Lnet/minecraftforge/common/crafting/conditions/ICondition;");
    }
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.NotCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.NotCondition#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.NotCondition#hashCode()I");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.NotCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
