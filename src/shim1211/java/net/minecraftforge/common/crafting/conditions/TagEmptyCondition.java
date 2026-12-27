package net.minecraftforge.common.crafting.conditions;
import com.google.gson.JsonObject;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.CraftingHelper;

import java.util.Collection;
import net.minecraft.class_1792;
import net.minecraft.class_2960;
import net.minecraft.class_7924;
import net.minecraft.class_6862;
import net.minecraftforge.common.crafting.conditions.ICondition.IContext;

/**
 * 「某个物品标签为空」的条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * id {@code forge:tag_empty}、三个构造器与 {@code context.getTag(tag).isEmpty()} 判据按 {@code javap -p -c} 对齐）。
 *
 * <p>三个构造器：{@code (String location)} 走 {@code new ResourceLocation(String)}（单串形态），
 * {@code (String namespace, String path)} 走两参形态，两者最后都 {@code TagKey.create(Registries.ITEM, …)}；
 * {@code (ResourceLocation)} 直接给键。
 *
 * <p>判据是「这一次求值上下文里的标签成员为空」，**不是**「注册表里没有这个标签名」。
 * 两者在「标签声明了但没成员」时结果相同；标签根本不存在时这条答 {@code true}（上下文给空集合），
 * 而那正是上游的行为——别在这里改成「先查注册表里有没有」。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class TagEmptyCondition implements ICondition {

    private static final class_2960 NAME = class_2960.method_60655("forge", "tag_empty");
    private final class_6862<class_1792> tag;

    public TagEmptyCondition(String location) {
        this(class_2960.method_60654(location));
    }

    public TagEmptyCondition(String namespace, String path) {
        this(class_2960.method_60655(namespace, path));
    }

    public TagEmptyCondition(class_2960 tagName) {
        this.tag = class_6862.method_40092(class_7924.field_41197, tagName);
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        Collection<?> entries = context.getTag(tag);
        return entries.isEmpty();
    }

    @Override
    public String toString() {
        return "tag_empty(" + tag + ")";
    }
    /** 上游 {@code TagEmptyCondition.Serializer}：{@code tag} 字段。 */
    public static class Serializer implements IConditionSerializer<TagEmptyCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, TagEmptyCondition value) {
            json.addProperty("tag", value.tag.comp_327().toString());
        }

        @Override
        public TagEmptyCondition read(JsonObject json) {
            return new TagEmptyCondition(class_2960.method_60654(class_3518.method_15265(json, "tag")));
        }

        @Override
        public class_2960 getID() {
            return TagEmptyCondition.NAME;
        }
    }
    // region forge1211gen net/minecraftforge/common/crafting/conditions/TagEmptyCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/crafting/conditions/TagEmptyCondition
    public TagEmptyCondition(net.minecraft.class_6862 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TagEmptyCondition#<init>(Lnet/minecraft/class_6862;)V");
    }
    public com.mojang.serialization.MapCodec codec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TagEmptyCondition#codec()Lcom/mojang/serialization/MapCodec;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TagEmptyCondition#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TagEmptyCondition#hashCode()I");
    }
    public net.minecraft.class_6862 tag() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TagEmptyCondition#tag()Lnet/minecraft/class_6862;");
    }
    public boolean test(net.minecraftforge.common.crafting.conditions.ICondition.IContext a0, com.mojang.serialization.DynamicOps a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.conditions.TagEmptyCondition#test(Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;Lcom/mojang/serialization/DynamicOps;)Z");
    }
    // endregion forge1211gen2
}
