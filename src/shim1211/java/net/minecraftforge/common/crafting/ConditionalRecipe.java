package net.minecraftforge.common.crafting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.class_1860;
import net.minecraft.class_1863;
import net.minecraft.class_1865;
import net.minecraft.class_2444;
import net.minecraft.class_2540;
import net.minecraft.class_2960;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.registries.ObjectHolder;
import org.jetbrains.annotations.Nullable;

/**
 * 上游 Forge 47.4.28 的 {@code ConditionalRecipe}：把若干「条件 + 配方」成对写进一份条件配方 json，
 * 加载时逐条跑条件、取第一条成立的配方。{@code Serializer} 是条件配方的反序列化器。
 *
 * <p>语义与上游一致：{@code Builder.addRecipe} 要求当前有条件（否则抛），{@code build} 要求没有
 * 孤立条件且至少有一条配方；{@code Finished} 产出 {@code recipes} 数组（每项带 {@code conditions}
 * 与 {@code recipe}）以及可选的进度 json。
 */
public class ConditionalRecipe {

    @ObjectHolder(registryName = "recipe_serializer", value = "forge:conditional")
    public static final class_1865<class_1860<?>> SERIALZIER = null;

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final List<ICondition[]> conditions = new ArrayList<>();
        private final List<class_2444> recipes = new ArrayList<>();
        private class_2960 advId;
        private ConditionalAdvancement.Builder adv;
        private final List<ICondition> currentConditions = new ArrayList<>();

        public Builder addCondition(ICondition condition) {
            currentConditions.add(condition);
            return this;
        }

        public Builder addRecipe(Consumer<Consumer<class_2444>> callable) {
            callable.accept(this::addRecipe);
            return this;
        }

        public Builder addRecipe(class_2444 recipe) {
            if (currentConditions.isEmpty()) {
                throw new IllegalStateException("Can not add a recipe with no conditions.");
            }
            conditions.add(currentConditions.toArray(new ICondition[currentConditions.size()]));
            recipes.add(recipe);
            currentConditions.clear();
            return this;
        }

        public Builder generateAdvancement() {
            return generateAdvancement(null);
        }

        public Builder generateAdvancement(@Nullable class_2960 id) {
            ConditionalAdvancement.Builder builder = ConditionalAdvancement.builder();
            for (int i = 0; i < recipes.size(); i++) {
                for (ICondition cond : conditions.get(i)) {
                    builder = builder.addCondition(cond);
                }
                builder = builder.addAdvancement(recipes.get(i));
            }
            return setAdvancement(id, builder);
        }

        public Builder setAdvancement(ConditionalAdvancement.Builder advancement) {
            return setAdvancement(null, advancement);
        }

        public Builder setAdvancement(String namespace, String path, ConditionalAdvancement.Builder advancement) {
            return setAdvancement(class_2960.method_60655(namespace, path), advancement);
        }

        public Builder setAdvancement(@Nullable class_2960 id, ConditionalAdvancement.Builder advancement) {
            if (adv != null) {
                throw new IllegalStateException("Invalid ConditionalRecipeBuilder, Advancement already set");
            }
            advId = id;
            adv = advancement;
            return this;
        }

        public void build(Consumer<class_2444> consumer, String namespace, String path) {
            build(consumer, class_2960.method_60655(namespace, path));
        }

        public void build(Consumer<class_2444> consumer, class_2960 id) {
            if (!currentConditions.isEmpty()) {
                throw new IllegalStateException("Invalid ConditionalRecipe builder, Orphaned conditions");
            }
            if (recipes.isEmpty()) {
                throw new IllegalStateException("Invalid ConditionalRecipe builder, No recipes");
            }
            if (advId == null && adv != null) {
                advId = class_2960.method_60655(id.method_12836(), "recipes/" + id.method_12832());
            }
            consumer.accept(new Finished(id, conditions, recipes, advId, adv));
        }
            // region forge1211gen2 net/minecraftforge/common/crafting/ConditionalRecipe$Builder
        public net.minecraftforge.common.crafting.ConditionalRecipe.Builder advancement(net.minecraft.class_2960 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Builder#advancement(Lnet/minecraft/class_2960;)Lnet/minecraftforge/common/crafting/ConditionalRecipe$Builder;");
        }
        public net.minecraftforge.common.crafting.ConditionalRecipe.Builder condition(net.minecraftforge.common.crafting.conditions.ICondition a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Builder#condition(Lnet/minecraftforge/common/crafting/conditions/ICondition;)Lnet/minecraftforge/common/crafting/ConditionalRecipe$Builder;");
        }
        public net.minecraftforge.common.crafting.ConditionalRecipe.Builder mainCondition(net.minecraftforge.common.crafting.conditions.ICondition a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Builder#mainCondition(Lnet/minecraftforge/common/crafting/conditions/ICondition;)Lnet/minecraftforge/common/crafting/ConditionalRecipe$Builder;");
        }
        public net.minecraftforge.common.crafting.ConditionalRecipe.Builder recipe(java.util.function.Consumer a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Builder#recipe(Ljava/util/function/Consumer;)Lnet/minecraftforge/common/crafting/ConditionalRecipe$Builder;");
        }
        // endregion forge1211gen2
    }

    private static class Finished implements class_2444 {
        private final class_2960 id;
        private final List<ICondition[]> conditions;
        private final List<class_2444> recipes;
        private final class_2960 advId;
        private final ConditionalAdvancement.Builder adv;

        private Finished(class_2960 id, List<ICondition[]> conditions, List<class_2444> recipes,
                @Nullable class_2960 advId, @Nullable ConditionalAdvancement.Builder adv) {
            this.id = id;
            this.conditions = conditions;
            this.recipes = recipes;
            this.advId = advId;
            this.adv = adv;
        }

        @Override
        public void method_10416(JsonObject json) {
            JsonArray array = new JsonArray();
            json.add("recipes", array);
            for (int x = 0; x < conditions.size(); x++) {
                JsonObject holder = new JsonObject();
                JsonArray conds = new JsonArray();
                for (ICondition c : conditions.get(x)) {
                    conds.add(CraftingHelper.serialize(c));
                }
                holder.add("conditions", conds);
                holder.add("recipe", recipes.get(x).method_17799());
                array.add(holder);
            }
        }

        @Override
        public class_2960 method_10417() {
            return id;
        }

        @Override
        public class_1865<?> method_17800() {
            return SERIALZIER;
        }

        @Override
        public JsonObject method_10415() {
            return adv == null ? null : adv.write();
        }

        @Override
        public class_2960 method_10418() {
            return advId;
        }
    }

    public static class Serializer<T extends class_1860<?>> implements class_1865<T> {
        @Override
        public T method_8121(class_2960 recipeId, JsonObject json) {
            return fromJson(recipeId, json, ICondition.IContext.EMPTY);
        }

        public T fromJson(class_2960 recipeId, JsonObject json, ICondition.IContext context) {
            JsonArray items = class_3518.method_15261(json, "recipes");
            int idx = 0;
            for (JsonElement ele : items) {
                if (!ele.isJsonObject()) {
                    throw new JsonSyntaxException("Invalid recipes entry at index " + idx + " Must be JsonObject");
                }
                if (CraftingHelper.processConditions(
                        class_3518.method_15261(ele.getAsJsonObject(), "conditions"), context)) {
                    return (T) class_1863.method_17720(recipeId,
                            class_3518.method_15296(ele.getAsJsonObject(), "recipe"));
                }
                idx++;
            }
            return null;
        }

        @Override
        public T method_8122(class_2960 recipeId, class_2540 buffer) {
            return null;
        }

        @Override
        public void method_8124(class_2540 buffer, T recipe) {
        }
    }
public static class Holder {
}
public static class InnerAdvancement {
    public net.minecraftforge.common.crafting.conditions.ICondition condition() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerAdvancement#condition()Lnet/minecraftforge/common/crafting/conditions/ICondition;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerAdvancement#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerAdvancement#hashCode()I");
    }
    public com.google.gson.JsonObject json() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerAdvancement#json()Lcom/google/gson/JsonObject;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerAdvancement#toString()Ljava/lang/String;");
    }
}
public static class InnerRecipe {
    public net.minecraftforge.common.crafting.conditions.ICondition condition() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerRecipe#condition()Lnet/minecraftforge/common/crafting/conditions/ICondition;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerRecipe#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerRecipe#hashCode()I");
    }
    public net.minecraft.class_1860 recipe() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerRecipe#recipe()Lnet/minecraft/class_1860;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.InnerRecipe#toString()Ljava/lang/String;");
    }
}
public static class Wrapper implements net.minecraft.class_1860 {
    public boolean canCraftInDimensions(int a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Wrapper#canCraftInDimensions(II)Z");
    }
    public net.minecraft.class_1799 getResultItem(net.minecraft.class_7225.class_7874 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Wrapper#getResultItem(Lnet/minecraft/class_7225.class_7874;)Lnet/minecraft/class_1799;");
    }
    public net.minecraft.class_1865 getSerializer() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Wrapper#getSerializer()Lnet/minecraft/class_1865;");
    }
    public net.minecraft.class_3956 getType() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalRecipe.Wrapper#getType()Lnet/minecraft/class_3956;");
    }
    public net.minecraft.class_3956 method_17716() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_17716：1.20.1 的 Recipe 接口未包含此方法");
    }
    public net.minecraft.class_1865 method_8119() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_8119：1.20.1 的 Recipe 接口方法名（intermediary）");
    }
    public boolean method_8115(net.minecraft.class_1263 a0, net.minecraft.class_1937 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_8115");
    }
    public net.minecraft.class_1799 method_8116(net.minecraft.class_1263 a0, net.minecraft.class_5455 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_8116");
    }
    public boolean method_8113(int a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_8113");
    }
    public net.minecraft.class_1799 method_8110(net.minecraft.class_5455 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_8110");
    }
    public net.minecraft.class_2960 method_8114() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ConditionalRecipe.Wrapper.method_8114");
    }

}
    public net.minecraft.class_9139 method_56104() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 1.21.1 的 RecipeSerializer#streamCodec，语义未实现");
    }
    public net.minecraft.class_1799 method_8110(net.minecraft.class_7225.class_7874 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 1.21.1 的 Recipe#assemble 新签名，语义未实现");
    }
}
