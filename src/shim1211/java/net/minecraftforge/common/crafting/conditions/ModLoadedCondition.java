package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonObject;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import net.minecraft.class_2960;
import net.minecraftforge.fml.ModList;

/**
 * 「某个模组装了才算」的条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * id {@code forge:mod_loaded} 与 {@code ModList.get().isLoaded(modid)} 的判据按 {@code javap -p -c} 对齐）。
 *
 * <p>判据问的是**我们自己的** {@code ModList}（本次装载的模组表），不去问任何上游加载器——
 * 唯一主导原则里「加载器身份查询由我们作答」那一条的直接体现。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ModLoadedCondition implements ICondition {

    private static final class_2960 NAME = class_2960.method_60655("forge", "mod_loaded");
    private final String modid;

    public ModLoadedCondition(String modid) {
        this.modid = modid;
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return ModList.get().isLoaded(modid);
    }

    @Override
    public String toString() {
        return "mod_loaded(" + modid + ")";
    }
    /** 上游 {@code ModLoadedCondition.Serializer}：{@code modid} 字段。 */
    public static class Serializer implements IConditionSerializer<ModLoadedCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, ModLoadedCondition value) {
            json.addProperty("modid", value.modid);
        }

        @Override
        public ModLoadedCondition read(JsonObject json) {
            return new ModLoadedCondition(class_3518.method_15265(json, "modid"));
        }

        @Override
        public class_2960 getID() {
            return ModLoadedCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/ModLoadedCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/ModLoadedCondition
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ModLoadedCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ModLoadedCondition#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ModLoadedCondition#hashCode()I");
    }
    public java.lang.String modid() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ModLoadedCondition#modid()Ljava/lang/String;");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.ModLoadedCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
